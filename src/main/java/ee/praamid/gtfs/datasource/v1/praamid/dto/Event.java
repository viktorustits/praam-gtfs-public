package ee.praamid.gtfs.datasource.v1.praamid.dto;

import java.util.Date;
import lombok.Getter;
import lombok.Setter;

/** A sailing. It does not say which direction it sails: that is the direction it was asked for. */
@Getter
@Setter
public class Event {
  private String uid;
  private Date dtstart;
  private Date dtend;
  private Ship ship;
}
