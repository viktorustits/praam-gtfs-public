package ee.praamid.gtfs.datasource.v1.praamid.dto;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ListResponse<T> {
  private Integer totalCount;
  private List<T> items;
}
