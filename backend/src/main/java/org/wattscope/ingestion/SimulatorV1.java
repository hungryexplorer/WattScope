package org.wattscope.ingestion;

import java.time.Instant;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

/** Frozen model used by the V2 database migration and v1 simulator. */
public final class SimulatorV1 {
    private SimulatorV1() {}
    public static List<Interval> generate(Interval.Range range, int seed) {
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        var result = new ArrayList<Interval>(range.slots());
        for (Instant t=range.from(); t.isBefore(range.to()); t=t.plusSeconds(Interval.STEP)) {
            int min = Interval.minute(t);
            int base;
            if (min >= 420 && min < 540) base = 900;
            else if (min >= 1080 && min < 1320) base = 1600;
            else if (min >= 360 && min < 1380) base = 500;
            else base = 250;
            String key = "v1|" + seed + "|" + t.getEpochSecond()/900;
            byte[] digest = hash.digest(key.getBytes(StandardCharsets.UTF_8));
            int noise = (Byte.toUnsignedInt(digest[0])*256 + Byte.toUnsignedInt(digest[1]))%101 - 50;
            result.add(new Interval(t,base+noise,"SIMULATED",null));
        }
        return result;
    }
}
