package org.wattscope.analytics;

import java.math.*;
import java.time.*;
import java.util.*;
import org.wattscope.ingestion.Interval;
import org.wattscope.tariff.Tariffs.Period;
import org.wattscope.web.Input;

public final class Reports {
    private Reports() {}
    public record Latest(Instant start,int avgPowerW,String source) {}
    public record Summary(Instant from,Instant to,int expectedSlots,int elapsedSlots,int observedSlots,
                          Map<String,Integer> sourceCounts,String energyKwh,Latest latest) {}
    public record Bucket(Instant from,Instant to,int expectedSlots,int elapsedSlots,int observedSlots,String energyKwh) {}
    public record Series(Instant from,Instant to,String bucket,String timeZone,List<Bucket> items) {}
    public record Fee(int startMin,int endMin,String label,String rate,int observedSlots,String energyKwh,String costExact) {}
    public record Cost(Instant from,Instant to,String tariffId,String currency,String timeZone,int expectedSlots,
                       int elapsedSlots,int observedSlots,String energyKwh,String costExact,String estimatedCost,List<Fee> periods) {}

    private static String energy(long watts,int count) {
        return count==0 ? null : Interval.energy(watts).toPlainString();
    }
    public static Summary summary(Interval.Range range,List<Interval> rows,Instant asOf) {
        int csv=0;
        long watts=0;
        for (var row:rows) {
            if (row.source().equals("CSV")) csv++;
            watts+=row.avgPowerW();
        }
        var last=rows.isEmpty()?null:rows.getLast();
        return new Summary(range.from(),range.to(),range.slots(),range.elapsed(asOf),rows.size(),
            Map.of("CSV",csv,"SIMULATED",rows.size()-csv),energy(watts,rows.size()),
            last==null?null:new Latest(last.start(),last.avgPowerW(),last.source()));
    }

    private static Instant nextBoundary(Instant start,String unit) {
        var local=start.atZone(Interval.ZONE);
        return switch(unit) {
            case "HOUR" -> local.withMinute(0).plusHours(1).toInstant();
            case "DAY" -> local.toLocalDate().plusDays(1).atStartOfDay(Interval.ZONE).toInstant();
            case "MONTH" -> local.toLocalDate().withDayOfMonth(1).plusMonths(1).atStartOfDay(Interval.ZONE).toInstant();
            default -> throw Input.bad("bucket");
        };
    }
    public static Series series(Interval.Range range,List<Interval> rows,Instant now,String unit) {
        var buckets=new ArrayList<Bucket>();
        int i=0;
        for (Instant start=range.from();start.isBefore(range.to());) {
            Instant next=nextBoundary(start,unit);
            Instant end=next.isAfter(range.to())?range.to():next;
            int first=i;
            long watts=0;
            while (i<rows.size() && rows.get(i).start().isBefore(end)) watts+=rows.get(i++).avgPowerW();
            var bounds=new Interval.Range(start,end);
            buckets.add(new Bucket(start,end,bounds.slots(),bounds.elapsed(now),i-first,energy(watts,i-first)));
            start=end;
        }
        return new Series(range.from(),range.to(),unit,Interval.ZONE.getId(),buckets);
    }
    public static Cost cost(Interval.Range range,List<Interval> rows,Instant now,String id,List<Period> periods) {
        int[] counts=new int[periods.size()];
        long[] powers=new long[periods.size()];
        for (var row:rows) {
            int minute=Interval.minute(row.start());
            for (int i=0;i<periods.size();i++) {
                if (minute<periods.get(i).endMin()) {
                    powers[i]+=row.avgPowerW();
                    counts[i]++;
                    break;
                }
            }
        }
        long watts=0;
        BigDecimal total=BigDecimal.ZERO.setScale(9);
        var fees=new ArrayList<Fee>();
        for (int i=0;i<periods.size();i++) {
            var period=periods.get(i);
            watts+=powers[i];
            BigDecimal exact=Interval.energy(powers[i]).multiply(new BigDecimal(period.rate()));
            total=total.add(exact);
            fees.add(new Fee(period.startMin(),period.endMin(),period.label(),period.rate(),counts[i],
                energy(powers[i],counts[i]),counts[i]==0?null:exact.toPlainString()));
        }
        return new Cost(range.from(),range.to(),id,"CNY",Interval.ZONE.getId(),range.slots(),range.elapsed(now),
            rows.size(),energy(watts,rows.size()),rows.isEmpty()?null:total.toPlainString(),
            rows.isEmpty()?null:total.setScale(2,RoundingMode.HALF_UP).toPlainString(),fees);
    }
}
