package ee.praamid.gtfs.datasource.v1.praamid.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class Direction {
  private String code;
  private String name;
  private Port fromPort;
  private Port toPort;
}
