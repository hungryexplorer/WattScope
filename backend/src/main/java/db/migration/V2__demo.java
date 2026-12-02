package db.migration;

import java.sql.Timestamp;
import org.flywaydb.core.api.migration.*;
import org.wattscope.ingestion.*;

public class V2__demo extends BaseJavaMigration {
    @Override public Integer getChecksum() { return 20250602; }
    @Override public void migrate(Context context) throws Exception {
        var conn = context.getConnection();
        try (var statement = conn.createStatement()) {
            statement.executeUpdate("INSERT INTO meter(id,name,location) VALUES('demo-home','Demo home','Apartment')");
            statement.executeUpdate("INSERT INTO device(meter_id,id,name) VALUES('demo-home','main-circuit','Main circuit')");
            statement.executeUpdate("""
                INSERT INTO tariff_plan(id,name,kind) VALUES
                ('example-flat','Example flat rate','FLAT'),('example-tou','Example time of use','TOU')
                """);
            statement.executeUpdate("""
                INSERT INTO tariff_period(plan_id,start_min,end_min,label,rate) VALUES
                ('example-flat',0,1440,'All day',0.6000),('example-tou',0,480,'Off-peak',0.3000),
                ('example-tou',480,1080,'Standard',0.6000),('example-tou',1080,1320,'Peak',1.2000),
                ('example-tou',1320,1440,'Standard',0.6000)
                """);
        }
        var range = Interval.Range.parse("2025-06-02T00:00:00+08:00","2025-06-09T00:00:00+08:00",7);
        try (var statement = conn.prepareStatement("""
            INSERT INTO interval_reading(meter_id,start_at,avg_power_w,source) VALUES('demo-home',?,?,'SIMULATED')
            """)) {
            for (var row : SimulatorV1.generate(range,42)) {
                statement.setTimestamp(1,Timestamp.from(row.start()));
                statement.setInt(2,row.avgPowerW());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }
}
