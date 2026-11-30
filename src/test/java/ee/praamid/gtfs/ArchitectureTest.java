package ee.praamid.gtfs;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import ee.praamid.gtfs.datasource.v1.DataSource;

/**
 * The package layering, kept by the build rather than by convention.
 *
 * <pre>
 * api.vN ──► businesslogic.vN ──► datasource.vN ◄── datasource.vN.&lt;name&gt;   one package per source:
 *                   │  │           (DataSource)           │                client, dto, mapping,
 *                   │  ▼                                  │                reference
 *                   │ storage (FileStorage, unversioned)  │
 *                   ▼                                     │
 *                 gtfs ◄──────────────────────────────────┘ (may use)
 *           (GtfsArchive, unversioned)
 * </pre>
 *
 * <p>Each of the three layers is versioned: its classes live in a {@code vN} package
 * ({@code api.v1}, {@code businesslogic.v1}, {@code datasource.v1}), so a breaking change to a
 * layer goes into a new version next to the old one instead of changing it in place. {@code gtfs}
 * is shared plumbing under all of them and carries no version; so is {@code storage}, which only
 * the business logic uses.
 *
 * <p>The rules name roles and patterns, not versions or sources: {@code datasource.vN} itself
 * holds the contract and every package below it is a data source, so a new version or a new
 * source is held to the same rules without editing this class.
 */
@AnalyzeClasses(packages = "ee.praamid.gtfs", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  private static final String API = "ee.praamid.gtfs.api..";
  private static final String BUSINESS_LOGIC = "ee.praamid.gtfs.businesslogic..";
  private static final String DATASOURCE_LAYER = "ee.praamid.gtfs.datasource..";
  /** The contract alone: classes directly in a version package, not its subpackages. */
  private static final String DATASOURCE = "ee.praamid.gtfs.datasource.*";
  private static final String GTFS = "ee.praamid.gtfs.gtfs..";
  private static final String STORAGE = "ee.praamid.gtfs.storage..";

  private static final DescribedPredicate<JavaClass> DATA_SOURCES =
      resideInAPackage(DATASOURCE + "..").and(not(resideInAPackage(DATASOURCE)))
          .as("data source implementations");

  @ArchTest
  static final ArchRule layers = layeredArchitecture().consideringOnlyDependenciesInLayers()
      .layer("Api").definedBy(API)
      .layer("BusinessLogic").definedBy(BUSINESS_LOGIC)
      .layer("DataSource").definedBy(DATASOURCE)
      .layer("DataSources").definedBy(DATA_SOURCES)
      .layer("Gtfs").definedBy(GTFS)
      .layer("Storage").definedBy(STORAGE)
      .whereLayer("Api").mayNotBeAccessedByAnyLayer()
      .whereLayer("BusinessLogic").mayOnlyBeAccessedByLayers("Api")
      .whereLayer("DataSource").mayOnlyBeAccessedByLayers("BusinessLogic", "DataSources")
      // Nothing reaches into a source: the container wires it in behind DataSource
      .whereLayer("DataSources").mayNotBeAccessedByAnyLayer()
      .whereLayer("Gtfs").mayOnlyBeAccessedByLayers("BusinessLogic", "DataSources")
      .whereLayer("Storage").mayOnlyBeAccessedByLayers("BusinessLogic");

  /** Every class of a versioned layer sits in that layer's {@code vN} package, not beside it. */
  @ArchTest
  static final ArchRule layersAreVersioned = classes()
      .that().resideInAnyPackage(API, BUSINESS_LOGIC, DATASOURCE_LAYER)
      .should().haveNameMatching("ee\\.praamid\\.gtfs\\.(api|businesslogic|datasource)\\.v\\d+\\..+")
      .as("classes of api, businesslogic and datasource should reside in a version package (vN)");

  /** Sources share the contract and nothing else, so adding or removing one touches no other. */
  @ArchTest
  static final ArchRule dataSourcesAreIndependent = slices()
      .matching("ee.praamid.gtfs.datasource.(*).(*)..")
      .should().notDependOnEachOther();

  /** A source converts what it already fetched: its mapping asks neither the API nor the source. */
  @ArchTest
  static final ArchRule mappingOnlyReadsFetchedData = noClasses()
      .that().resideInAPackage("ee.praamid.gtfs.datasource.*.*.mapping..")
      .should().dependOnClassesThat().resideInAPackage("ee.praamid.gtfs.datasource.*.*.client..")
      .orShould().dependOnClassesThat().implement(DataSource.class);

  /** A source's reference data is plain facts: no project types, no GTFS library, no framework. */
  @ArchTest
  static final ArchRule referenceIsPlainData = classes()
      .that().resideInAPackage("ee.praamid.gtfs.datasource.*.*.reference..")
      .should().onlyDependOnClassesThat()
      .resideInAnyPackage("ee.praamid.gtfs.datasource.*.*.reference..", "java..");
}
