package com.joel.forge;

import java.time.*;
import org.json.JSONObject;

final class SleepTimes {
  static void save(JSONObject d, boolean enabled, int bed, int wake, int days, ZonedDateTime now) {
    if (bed < 0 || bed > 1439 || wake < 0 || wake > 1439 || bed == wake)
      throw new IllegalArgumentException("Choose different bedtime and wake-up times.");
    if (days < 0 || days > 127 || (enabled && days == 0))
      throw new IllegalArgumentException("Choose at least one night.");
    long epoch = now.toInstant().toEpochMilli(), manual = 0;
    if (enabled && d.optLong("sleepManualUntil") > epoch) {
      ZonedDateTime end = now.toLocalDate().atTime(wake / 60, wake % 60).atZone(now.getZone());
      if (!end.isAfter(now))
        end = now.toLocalDate().plusDays(1).atTime(wake / 60, wake % 60).atZone(now.getZone());
      manual = end.toInstant().toEpochMilli();
    }
    Engine.put(d, "sleepEnabled", enabled);
    Engine.put(d, "sleepStart", bed);
    Engine.put(d, "sleepEnd", wake);
    Engine.put(d, "sleepDays", days);
    Engine.put(d, "sleepManualUntil", manual);
  }
}
