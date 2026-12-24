# praam-gtfs

Publishes the Praamid ferry schedule as a GTFS Schedule feed (`gtfs.zip`). Built on
[Quarkus](https://quarkus.io/) 4 and Java 25.

## Configuration

Settings live in `src/main/resources/application.properties`. Any of them can be overridden at
run time without rebuilding, in order of precedence:

1. a system property: `java -Dfeed.days=14 -jar build/quarkus-app/quarkus-run.jar`
2. an environment variable: the property name upper-cased, with every character that is not a
   letter or digit replaced by `_` (`file-storage.minio.secret-key` → `FILE_STORAGE_MINIO_SECRET_KEY`)
3. a `.env` file in the working directory, with the same names as environment variables
4. `config/application.properties` in the working directory
5. `application.properties` packaged in the application

A setting can be limited to one profile by prefixing it with `%dev.`, `%test.` or `%prod.`
(e.g. `%dev.feed.days=3`).

**Value formats**

- *Durations* take a number with a unit — `10S`, `15M`, `1H`, `2D` — or ISO-8601 (`PT15M`).
  Note that in a duration `M` means **minutes**.
- *Sizes* take a number with an optional unit — `32K`, `500M`, `2G` (powers of 1024).

### Praamid API client — `praamid-client.*`

Where the ferry data is fetched from. **All three are required** and have no built-in default;
a missing or malformed value stops the application at startup.

| Property | Type | Value in `application.properties` | Description |
|---|---|---|---|
| `praamid-client.base-url` | URL | `https://www.praamid.ee/online` | Base URL of the Praamid online API. `/directions` and `/events` are called under it. |
| `praamid-client.cache-duration` | duration | `15M` | How long responses from the Praamid API (directions and events) are cached before being fetched again. |
| `praamid-client.max-header-size` | size | `32K` | Largest HTTP response header the client accepts from the Praamid API. Raise it if the API's responses fail with header-too-large errors. |

> In tests (`src/test/resources/application.properties`) `cache-duration` is `10S`.

### Feed — `feed.*`

What the published feed covers.

| Property | Type | Default | Description |
|---|---|---|---|
| `feed.days` | integer | `30` | How many days after today the feed runs to. Today is always included, so the feed covers `days + 1` days. |
| `feed.cache-duration` | duration | none, required (`5M` in `application.properties`) | How long a built `gtfs.zip` is served from the Quarkus cache `feed-archive`, keyed by the window's dates. A request within that time gets the same response with no work done: no API calls, no conversion, no file-storage save. A new day is a new window, so it is built afresh. Failed builds are not cached. `0S` turns it off. The feed can lag the API by up to this plus `praamid-client.cache-duration`. |
| `feed.publisher.name` | string | `praam-gtfs` | `feed_publisher_name` (and `feed_id`) in `feed_info.txt`. The feed is published by this application; the timetable's operator (TS Laevad) is credited as the agency in `agency.txt`. |
| `feed.publisher.url` | URL | none, required (`https://github.com/viktorustits/praam-gtfs` in `application.properties`) | `feed_publisher_url` in `feed_info.txt`. |
| `feed.publisher.contact-email` | e-mail | unset | `feed_contact_email`: where to report problems with the feed itself. Left out of the file when unset. |
| `feed.publisher.contact-url` | URL | unset | `feed_contact_url`, as above. |

### Archive storage — `file-storage.*`

Optional. When enabled, a copy of every `gtfs.zip` served is saved for tracing. Copies are never
served back from storage.

- An archive identical to the last one saved is not saved again; the existing copy has its
  last-modified time updated instead.
- Copies are deleted `file-storage.days` after they were last saved.
- When `days` is more than 1, each UTC day's copies go under a prefix (locally, a subdirectory)
  of their own, named `yyyy-MM-dd`.
- Before each save, the oldest copies are deleted until the new one fits under `max-size`.
  A cleanup job also runs every `cleanup-interval` for copies expiring between saves.
- The target directory or bucket is created if missing.

| Property | Type | Default | Description |
|---|---|---|---|
| `file-storage.enabled` | boolean | `false` | Whether copies are saved at all. When `false` or unset, no other `file-storage.*` setting is needed or checked. (`true` in the shipped `application.properties`.) |
| `file-storage.type` | `local` \| `minio` | `local` | Where copies go: a local directory, or a MinIO (or other S3-compatible) bucket. Only the settings for the chosen type need to be set. |
| `file-storage.days` | integer ≥ 1 | `1` | Days a copy is kept after it was last saved. |
| `file-storage.max-size` | size > 0 | `2G` | Most the storage may hold in total. |
| `file-storage.cleanup-interval` | duration | `5M` | How often the cleanup job runs. |

**`type=local`**

| Property | Required | Value in `application.properties` | Description |
|---|---|---|---|
| `file-storage.local.directory` | yes | `file-storage` | Directory copies are saved in, relative to the working directory unless absolute. (`build/test-file-storage` in tests.) |

**`type=minio`** — all four are required.

| Property | Example | Description |
|---|---|---|
| `file-storage.minio.url` | `http://localhost:9000` | URL of the MinIO / S3-compatible server. |
| `file-storage.minio.bucket` | `gtfs-archives` | Bucket copies are saved in. |
| `file-storage.minio.access-key` | | Access key. |
| `file-storage.minio.secret-key` | | Secret key. Keep it out of `application.properties`; set it as the environment variable `FILE_STORAGE_MINIO_SECRET_KEY`. |

**Misconfiguration.** The `file-storage.*` settings are checked at startup (only when enabled,
and only those of the type in use). If any is invalid — `days` below 1, `max-size` not positive,
a required setting for the chosen type missing or blank, or a MinIO URL the client cannot use —
every problem is logged as an error and the application **starts anyway with storage disabled**,
since storage is only a trace. Check the startup log for `File storage is enabled` / `disabled`.

Example: MinIO storage, keeping a week of copies, configured through the environment:

```shell
export FILE_STORAGE_ENABLED=true
export FILE_STORAGE_TYPE=minio
export FILE_STORAGE_DAYS=7
export FILE_STORAGE_MINIO_URL=http://localhost:9000
export FILE_STORAGE_MINIO_BUCKET=gtfs-archives
export FILE_STORAGE_MINIO_ACCESS_KEY=...
export FILE_STORAGE_MINIO_SECRET_KEY=...
```

### Quarkus settings

`application.properties` also wires the settings above into Quarkus. These are derived values;
change the `praamid-client.*` and `feed.*` settings rather than these:

| Property | Set to |
|---|---|
| `quarkus.rest-client.praamid-client.url` | `${praamid-client.base-url}` |
| `quarkus.cache.caffeine.praamid-client-events.expire-after-write` | `${praamid-client.cache-duration}` |
| `quarkus.cache.caffeine.praamid-client-directions.expire-after-write` | `${praamid-client.cache-duration}` |
| `quarkus.cache.caffeine.feed-archive.expire-after-write` | `${feed.cache-duration}` |

`%test.quarkus.class-loading.parent-first-artifacts` is test-only: it keeps the GTFS validator
and ClassGraph from being loaded twice under the Quarkus test classloader.

Standard Quarkus settings apply too, e.g. `quarkus.http.port` (default `8080`) and
`quarkus.log.level`. See the [Quarkus configuration reference](https://quarkus.io/guides/all-config).

### Logging to Logstash — `quarkus.log.socket.*`

Optional, off by default. When enabled, every log record is also sent to Logstash as one line of
[ECS](https://www.elastic.co/guide/en/ecs/current/index.html) JSON over TCP, by the socket
handler of `quarkus-logging-json`. The console log is unchanged (plain text).

Records are queued and sent from a background thread, so a slow or unreachable Logstash never
holds up a request. If the queue (512 records) fills up, records are dropped. The handler
reconnects on its own once Logstash is back.

| Property | Value in `application.properties` | Description |
|---|---|---|
| `quarkus.log.socket.enabled` | `false` | Whether records are sent to Logstash. Turn it on with `QUARKUS_LOG_SOCKET_ENABLED=true`. |
| `quarkus.log.socket.endpoint` | `localhost:4560` | `host:port` of the Logstash `tcp` input. |
| `quarkus.log.socket.json.log-format` | `ecs` | Field names follow ECS: `@timestamp`, `log.level`, `log.logger`, `message`, `error.stack_trace`, `service.name` (from `quarkus.application.name`, `praam-gtfs`)… |
| `quarkus.log.socket.json.exception-output-type` | `formatted` | A stack trace is sent as one text field, not an array of frames. |
| `quarkus.log.socket.async.*` | `enabled=true`, `overflow=discard` | Send from a queue; drop records instead of blocking when it is full. |
| `quarkus.log.console.json.enabled` | `false` | Keeps the console in plain text: with `quarkus-logging-json` present it would otherwise switch to JSON. |

The `logstash/` directory has what the receiving end needs:

| File | What |
|---|---|
| `logstash/pipeline/praam-gtfs.conf` | The pipeline: a `tcp` input on port 4560 with the `json_lines` codec, and an Elasticsearch output into the data stream `logs-praam_gtfs-default`. The Elasticsearch address comes from `ELASTICSEARCH_HOSTS` (default `http://elasticsearch:9200`), the namespace from `LOG_NAMESPACE`. |
| `logstash/config/logstash.yml` | Logstash settings for the container. |
| `logstash/docker-compose.yml` | A local Elasticsearch, Logstash and Kibana (version `ELK_VERSION`, default `8.17.4`), with Elasticsearch security off: for local use only. |

To try it locally:

```shell
docker compose -f logstash/docker-compose.yml up -d
QUARKUS_LOG_SOCKET_ENABLED=true ./gradlew quarkusDev
```

then open Kibana at <http://localhost:5601> and, in Discover, create a data view for
`logs-praam_gtfs-*`. Against an Elasticsearch with security on, add `user`/`password` (or
`api_key`) and `ssl_enabled` to the `elasticsearch` output in the pipeline.

### Metrics over OpenTelemetry — `quarkus.otel.*`

Optional, off by default. When enabled, `quarkus-opentelemetry` pushes the metrics it records out
of the box over OTLP to an OpenTelemetry Collector, or anything else that accepts OTLP:

- HTTP server: `http.server.request.duration` and related, per route and status
- JVM: `jvm.memory.*`, `jvm.gc.duration`, `jvm.thread.count`, `jvm.cpu.*`, `jvm.class.*`…

and one of the application's own:

- `praamid.client.request.duration` (seconds): every request `PraamidOnlineClient` sends to the
  Praamid API. Its count is the number of requests. Answers from the client's cache are not
  requests and are not recorded. Attributes: `url.template` (`/events`, `/directions`) and, on a
  failed request only, `error.type`: the HTTP status for an error answer (also as
  `http.response.status_code`), or the exception class when there was no answer (timeout,
  refused connection).

They carry the service name `praam-gtfs` (from `quarkus.application.name`). Only metrics are
sent: no traces and no logs.

| Property | Value in `application.properties` | Description |
|---|---|---|
| `quarkus.otel.sdk.disabled` | `true` | Whether metrics are off. Turn them on with `QUARKUS_OTEL_SDK_DISABLED=false`. While off, nothing is recorded or sent. |
| `quarkus.otel.exporter.otlp.endpoint` | `http://localhost:9090/api/v1/otlp` | Where metrics are sent: OTLP over HTTP (`http/protobuf`). The default is a Prometheus on the same machine, with its OTLP receiver on (`--web.enable-otlp-receiver`); a collector's is usually `http://<host>:4318`. Set it with `QUARKUS_OTEL_EXPORTER_OTLP_ENDPOINT`. For gRPC, also set `QUARKUS_OTEL_EXPORTER_OTLP_PROTOCOL=grpc` and use port `4317`. |
| `quarkus.otel.metric.export.interval` | `60s` (default) | How often metrics are pushed. The unit is lowercase: with `5S` the application does not start. |
| `quarkus.otel.traces.enabled` | `true` | Must be on: Quarkus records the HTTP server metrics through tracing. Fixed at build time. |
| `quarkus.otel.traces.exporter`, `quarkus.otel.traces.sampler`, `quarkus.otel.propagators` | `none`, `always_off`, `none` | No traces are sampled or sent, and no trace header is added to requests to the Praamid API. |
| `quarkus.otel.logs.enabled` | `false` | No logs over OTLP (they go to Logstash instead). Fixed at build time. |

```shell
QUARKUS_OTEL_SDK_DISABLED=false \
QUARKUS_OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4318 \
java -jar build/quarkus-app/quarkus-run.jar
```

### Prometheus queries

For when the metrics end up in Prometheus. There, metric names get underscores and a unit, and the
service name becomes `job`.

#### Requests to the Praamid API

```promql
# Total since the application started
sum by (url_template) (praamid_client_request_duration_seconds_count{job="praam-gtfs"})

# In the last hour
sum by (url_template) (increase(praamid_client_request_duration_seconds_count{job="praam-gtfs"}[1h]))

# Average duration, in seconds
sum by (url_template) (rate(praamid_client_request_duration_seconds_sum{job="praam-gtfs"}[5m]))
/
sum by (url_template) (rate(praamid_client_request_duration_seconds_count{job="praam-gtfs"}[5m]))

# 95th percentile of the duration
histogram_quantile(0.95, sum by (le, url_template) (rate(praamid_client_request_duration_seconds_bucket{job="praam-gtfs"}[5m])))

# Failed in the last hour, by HTTP status or exception
sum by (url_template, error_type) (increase(praamid_client_request_duration_seconds_count{job="praam-gtfs", error_type!=""}[1h]))
```

#### Requests to the application

```promql
# Total since the application started
sum by (http_route, http_response_status_code) (http_server_request_duration_seconds_count{job="praam-gtfs"})

# Feed downloads in the last hour
sum(increase(http_server_request_duration_seconds_count{job="praam-gtfs", http_route="/v1/gtfs"}[1h]))

# Average duration, in seconds
sum by (http_route) (rate(http_server_request_duration_seconds_sum{job="praam-gtfs"}[5m]))
/
sum by (http_route) (rate(http_server_request_duration_seconds_count{job="praam-gtfs"}[5m]))

# 95th percentile of the duration
histogram_quantile(0.95, sum by (le, http_route) (rate(http_server_request_duration_seconds_bucket{job="praam-gtfs"}[5m])))

# Error answers (4xx, 5xx) in the last hour
sum by (http_route, http_response_status_code) (increase(http_server_request_duration_seconds_count{job="praam-gtfs", http_response_status_code=~"[45].."}[1h]))
```

#### Both on one graph, and the JVM

```promql
# Requests to the Praamid API and to the application, joined with `or`
sum by (url_template) (praamid_client_request_duration_seconds_count{job="praam-gtfs"})
or
sum by (http_route) (http_server_request_duration_seconds_count{job="praam-gtfs"})

# Memory used, in bytes (heap and non-heap)
sum by (jvm_memory_type) (jvm_memory_used_bytes{job="praam-gtfs"})
```

Reading the results:

- Answers from the cache are not requests to the Praamid API, so their number stays low.
- A duration graph has gaps where there were no requests in the window; widen `[5m]` to `[1h]`.
- `increase` is an estimate: it can be fractional, and misses what happened before the first push.
  For exact counts, use the totals.

## API documentation

The API is described by an OpenAPI document, served with Swagger UI in every profile
(`quarkus.swagger-ui.always-include=true`):

| URL | What |
|---|---|
| <http://localhost:8080/q/swagger-ui/> | Swagger UI, to read the API and try it out |
| <http://localhost:8080/q/openapi> | The OpenAPI document, as YAML (`?format=json` for JSON) |

The document's title, version and description are set by `quarkus.smallrye-openapi.info-*` in
`application.properties`; the endpoints are described by the annotations on the resources in
`api.v1`.

## Running in dev mode

```shell
./gradlew quarkusDev
```

The Dev UI is available in dev mode only, at <http://localhost:8080/q/dev/>.

## Building and running

Building and running need Java 25 (OneBusAway GTFS 15 is compiled for it).

```shell
./gradlew build
java -jar build/quarkus-app/quarkus-run.jar
```

`build/quarkus-app/quarkus-run.jar` is not an über-jar: its dependencies are in
`build/quarkus-app/lib/`. For an über-jar, build with `-Dquarkus.package.jar.type=uber-jar` and
run `java -jar build/*-runner.jar`.

### Docker image

The image is built from `src/main/docker/Dockerfile.jvm`: the `build/quarkus-app` built above, on
Red Hat's OpenJDK 25 runtime image (`ubi9/openjdk-25-runtime`), listening on port 8080.

```shell
./gradlew build
docker build -f src/main/docker/Dockerfile.jvm -t praam-gtfs .
docker run --rm -p 8080:8080 praam-gtfs
```

Settings are passed as environment variables (see [Configuration](#configuration)), e.g. to send
the logs to Logstash:

```shell
docker run --rm -p 8080:8080 \
  -e QUARKUS_LOG_SOCKET_ENABLED=true \
  -e QUARKUS_LOG_SOCKET_ENDPOINT=logstash.example.org:4560 \
  praam-gtfs
```

No port is published for Logstash: the application connects out to it. With local file storage,
copies go to `/deployments/file-storage` in the container; mount a volume there to keep them.
Extra JVM options go in `JAVA_OPTS_APPEND`.

### Native executable and native images

The application also compiles to a native executable (no JVM: starts in a few tens of
milliseconds), packaged by `src/main/docker/Dockerfile.native` (on `ubi9/ubi-minimal`) or
`src/main/docker/Dockerfile.native-micro` (on the smaller `ubi9-quarkus-micro-image`). Both take
the same settings as the JVM image, environment variables included; local file storage writes to
`/work/file-storage`.

```shell
# without GraalVM installed, build the executable inside a container (Docker running)
./gradlew build -Dquarkus.native.enabled=true -Dquarkus.package.jar.enabled=false \
  -Dquarkus.native.container-build=true
docker build -f src/main/docker/Dockerfile.native-micro -t praam-gtfs .
docker run --rm -p 8080:8080 praam-gtfs
```

`-Dquarkus.package.jar.enabled=false` is needed: the Gradle plugin builds either the JAR or the
native executable, not both at once.

**Reflection.** A native executable allows reflection only on classes registered for it at build
time. OneBusAway GTFS (writing the feed), the commons-beanutils2 converters it uses, and the MinIO
client with its XML library (MinIO storage) all depend on it and ship no registration of their own.
The Gradle task `generateNativeImageMetadata` (in `build.gradle`) generates one on every build,
from the libraries on the runtime classpath themselves, into
`build/generated/native-image-metadata/META-INF/native-image/`; nothing is listed by hand, so it
follows upgrades. A library that newly needs reflection is added to `reflectiveGroups` there.
`quarkus.native.additional-build-args` in `application.properties` has the MinIO client initialised
at startup, and `quarkus.native.resources.includes` keeps the REST client listener that raises the
response header limit.

**Tests.** `src/integrationTest` holds the tests of the packaged application, against the mock
Praamid API: `./gradlew quarkusIntTest` runs them against the JAR, `./gradlew testNative` against
the native executable. A native executable built in a container is a Linux one, so `testNative`
runs on Linux (e.g. in CI), or on macOS with GraalVM installed and without `container-build`.

See the [Quarkus Gradle guide](https://quarkus.io/guides/gradle-tooling) for more.
