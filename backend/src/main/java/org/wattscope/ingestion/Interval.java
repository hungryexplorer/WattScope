package org.wattscope.ingestion;

import java.math.BigDecimal;
import java.time.*;
import java.util.regex.Pattern;
import org.wattscope.web.Failure;

public record Interval(Instant start, int avgPowerW, String source, Integer recordNo) {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final long STEP = 900;
    static final Instant MIN = LocalDate.of(2000,1,1).atStartOfDay(ZONE).toInstant();
    static final Instant MAX = LocalDate.of(2100,1,1).atStartOfDay(ZONE).toInstant();
    private static final Pattern ISO = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(Z|[+-][0-9]{2}:[0-9]{2})");

    public static Instant timestamp(String raw, boolean end) {
        Instant value;
        try {
            if (raw == null || !ISO.matcher(raw).matches()) throw new DateTimeException("format");
            value = OffsetDateTime.parse(raw).toInstant();
        } catch (DateTimeException e) {
            throw Failure.invalid("INVALID_TIMESTAMP","Use an ISO timestamp with seconds and an explicit offset.");
        }
        if (value.getEpochSecond() % STEP != 0) throw Failure.invalid("NOT_GRID_ALIGNED","Time must align to a 15-minute window.");
        if (value.isBefore(MIN) || value.isAfter(MAX) || (!end && value.equals(MAX)))
            throw Failure.invalid("TIME_OUT_OF_RANGE","Time falls outside supported site dates.");
        return value;
    }
    public static BigDecimal energy(long watts) { return BigDecimal.valueOf(watts).multiply(new BigDecimal("0.00025")); }
    public static int minute(Instant stamp) {
        return stamp.atZone(ZONE).toLocalTime().toSecondOfDay()/60;
    }
    public record Range(Instant from, Instant to) {
        public static Range parse(String from, String to, int maxDays) {
            var a = timestamp(from,false);
            var b = timestamp(to,true);
            if (!a.isBefore(b) || Duration.between(a,b).compareTo(Duration.ofDays(maxDays)) > 0)
                throw Failure.invalid("INVALID_RANGE","Choose an increasing range of at most " + maxDays + " days.");
            return new Range(a,b);
        }
        public int slots() { return (int)(Duration.between(from,to).getSeconds()/STEP); }
        public int elapsed(Instant asOf) {
            return (int)Math.clamp((asOf.getEpochSecond()-from.getEpochSecond())/STEP,0L,(long)slots());
        }
    }
}
