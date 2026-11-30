package ee.praamid.gtfs.datasource.v1.praamid.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A port is known by its code: the same code under another name is still the same port. */
@Getter
@Setter
@NoArgsConstructor
public class Port {
  private String code;
  private String name;
}
