package org.wattscope.ingestion;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.wattscope.metering.Assets;
import org.wattscope.web.Failure;

@Service
public class ReadingWriter {
    public record Counts(int received,int inserted,int skipped) {}
    private final Assets assets;
    private final JdbcTemplate db;
    public ReadingWriter(Assets assets,JdbcTemplate db) { this.assets=assets; this.db=db; }

    @Transactional
    public Counts insert(String meter,List<Interval> rows) {
        assets.lock(meter,false);
        // Restrict lookup to submitted keys even if the CSV spans many years.
        var existing=new HashMap<Instant,Interval>();
        db.query("SELECT start_at,avg_power_w,source FROM interval_reading WHERE meter_id=? AND start_at=ANY(?)",
            ps -> {
                ps.setString(1,meter);
                var stamps=rows.stream().map(r->r.start().toString()).toArray(String[]::new);
                ps.setArray(2,ps.getConnection().createArrayOf("timestamptz",stamps));
            }, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                Instant stamp=rs.getTimestamp(1).toInstant();
                existing.put(stamp,new Interval(stamp,rs.getInt(2),rs.getString(3),null));
            });
        var fresh=new ArrayList<Interval>();
        for (var row : rows) {
            var old=existing.get(row.start());
            if (old==null) fresh.add(row);
            else if (old.avgPowerW()!=row.avgPowerW() || !old.source().equals(row.source())) {
                var detail=new LinkedHashMap<String,Object>();
                detail.put("start",row.start().toString());
                if (row.recordNo()!=null) detail.put("record",row.recordNo());
                throw new Failure(409,"READING_CONFLICT","An existing window has a different power or source.",detail);
            }
        }
        db.batchUpdate("INSERT INTO interval_reading(meter_id,start_at,avg_power_w,source) VALUES(?,?,?,?)",
            fresh,500,(ps,row)->{
                ps.setString(1,meter);
                ps.setTimestamp(2,Timestamp.from(row.start()));
                ps.setInt(3,row.avgPowerW());
                ps.setString(4,row.source());
            });
        return new Counts(rows.size(),fresh.size(),rows.size()-fresh.size());
    }
}
