package org.wattscope.analytics;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.wattscope.ingestion.Interval;
import org.wattscope.metering.Assets;
import org.wattscope.tariff.Tariffs;
import org.wattscope.web.Input;

@RestController
@RequestMapping("/api/v1/meters/{m}")
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class ReportApi {
    private final JdbcTemplate db;
    private final Assets assets;
    private final Tariffs tariffs;
    private final Clock clock;
    public ReportApi(JdbcTemplate db,Assets assets,Tariffs tariffs,Clock clock) {
        this.db=db; this.assets=assets; this.tariffs=tariffs; this.clock=clock;
    }
    private Interval.Range range(MultiValueMap<String,String> query,int limit) {
        return Interval.Range.parse(Input.query(query,"from"),Input.query(query,"to"),limit);
    }
    private List<Interval> rows(String meter,Interval.Range range) {
        assets.requireMeter(meter);
        return db.query("""
            SELECT start_at,avg_power_w,source FROM interval_reading
            WHERE meter_id=? AND start_at>=? AND start_at<? ORDER BY start_at
            """,(r,i)->new Interval(r.getTimestamp(1).toInstant(),r.getInt(2),r.getString(3),null),
            meter,Timestamp.from(range.from()),Timestamp.from(range.to()));
    }
    @GetMapping("/summary")
    public Reports.Summary summary(@PathVariable String m,@RequestParam MultiValueMap<String,String> query) {
        var range=range(query,366);
        return Reports.summary(range,rows(m,range),clock.instant());
    }
    @GetMapping("/series")
    public Reports.Series series(@PathVariable String m,@RequestParam MultiValueMap<String,String> query) {
        String unit=Input.query(query,"bucket");
        if (!Set.of("HOUR","DAY","MONTH").contains(unit)) throw Input.bad("bucket");
        var range=range(query,unit.equals("HOUR")?31:366);
        return Reports.series(range,rows(m,range),clock.instant(),unit);
    }
    @GetMapping("/cost")
    public Reports.Cost cost(@PathVariable String m,@RequestParam MultiValueMap<String,String> query) {
        var range=range(query,366);
        var plan=tariffs.find(Input.query(query,"tariffId"));
        return Reports.cost(range,rows(m,range),clock.instant(),plan.id(),plan.periods());
    }
    @GetMapping("/export.csv")
    public ResponseEntity<String> export(@PathVariable String m,@RequestParam MultiValueMap<String,String> query) {
        var range=range(query,90);
        var text=new StringBuilder("interval_start,avg_power_w\n");
        for (var row:rows(m,range)) text.append(row.start()).append(',').append(row.avgPowerW()).append('\n');
        String name=m+"-"+range.from().atZone(Interval.ZONE).toLocalDate()+".csv";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(name).build().toString())
                .body(text.toString());
    }
}
