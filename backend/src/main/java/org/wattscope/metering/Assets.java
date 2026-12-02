package org.wattscope.metering;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.annotation.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.wattscope.web.*;

@RestController
@RequestMapping("/api/v1/meters")
@Transactional
public class Assets {
    public record Meter(String id,String name,String location,boolean archived,Instant latestStart) {}
    public record Device(String meterId,String id,String name,boolean archived) {}
    public record Page<T>(List<T> items,int page,int size,long total) {}
    private static final String METERS = """
        SELECT m.*, (SELECT max(r.start_at) FROM interval_reading r WHERE r.meter_id=m.id) latest
        FROM meter m
        """;
    private static final RowMapper<Meter> METER = (r,i) -> {
        var latest = r.getTimestamp("latest");
        return new Meter(r.getString("id"),r.getString("name"),r.getString("location"),r.getBoolean("archived"),latest==null?null:latest.toInstant());
    };
    private static final RowMapper<Device> DEVICE = (r,i) -> new Device(r.getString("meter_id"),r.getString("id"),r.getString("name"),r.getBoolean("archived"));
    private final JdbcTemplate db;
    public Assets(JdbcTemplate db) { this.db=db; }

    public void requireMeter(String m) {
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM meter WHERE id=?)",Boolean.class,Input.id(m)))) throw Failure.missing();
    }
    public void lock(String m, boolean allowArchived) {
        var flags = db.queryForList("SELECT archived FROM meter WHERE id=? FOR UPDATE",Boolean.class,Input.id(m));
        if (flags.isEmpty()) throw Failure.missing();
        if (flags.getFirst() && !allowArchived) throw new Failure(409,"METER_ARCHIVED","Restore this meter before writing.");
    }
    @GetMapping
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<Meter> meters(@RequestParam MultiValueMap<String,String> query) {
        var page = Input.Page.parse(query);
        String filter = page.includeArchived() ? "" : " WHERE NOT m.archived";
        return new Page<>(db.query(METERS + filter + " ORDER BY m.id LIMIT ? OFFSET ?",METER,page.size(),page.offset()),
                page.page(),page.size(),db.queryForObject("SELECT count(*) FROM meter m" + filter,Long.class));
    }
    @GetMapping("/{m}")
    public Meter meter(@PathVariable String m) {
        return db.query(METERS+" WHERE m.id=?",METER,Input.id(m)).stream().findFirst().orElseThrow(Failure::missing);
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<Meter> create(@RequestBody JsonNode body) {
        Input.fields(body,"id","name","location");
        String id=Input.id(Input.string(body,"id"));
        db.update("INSERT INTO meter(id,name,location) VALUES(?,?,?)",id,Input.text(body,"name",80),location(body));
        return ResponseEntity.created(URI.create("/api/v1/meters/"+id)).body(meter(id));
    }
    private static String location(JsonNode body) {
        return body.path("location").isMissingNode() || body.path("location").isNull() ? null : Input.boundedText(body,"location",120);
    }
    @PatchMapping(value="/{m}",consumes="application/json")
    public Meter change(@PathVariable String m,@RequestBody JsonNode body) {
        Input.fields(body,"name","location","archived");
        lock(m,true);
        Meter old=meter(m);
        db.update("UPDATE meter SET name=?,location=?,archived=? WHERE id=?",
            body.has("name")?Input.text(body,"name",80):old.name(),
            body.has("location")?location(body):old.location(),
            body.has("archived")?Input.bool(body,"archived"):old.archived(),m);
        return meter(m);
    }
    @GetMapping("/{m}/devices")
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<Device> devices(@PathVariable String m,@RequestParam MultiValueMap<String,String> query) {
        requireMeter(m);
        var page=Input.Page.parse(query);
        String filter=" FROM device WHERE meter_id=?" + (page.includeArchived()?"":" AND NOT archived");
        return new Page<>(db.query("SELECT *"+filter+" ORDER BY id LIMIT ? OFFSET ?",DEVICE,m,page.size(),page.offset()),
                page.page(),page.size(),db.queryForObject("SELECT count(*)"+filter,Long.class,m));
    }
    @GetMapping("/{m}/devices/{d}")
    public Device device(@PathVariable String m,@PathVariable String d) {
        return db.query("SELECT * FROM device WHERE meter_id=? AND id=?",DEVICE,Input.id(m),Input.id(d))
                .stream().findFirst().orElseThrow(Failure::missing);
    }
    @PostMapping(value="/{m}/devices",consumes="application/json")
    public ResponseEntity<Device> addDevice(@PathVariable String m,@RequestBody JsonNode body) {
        Input.fields(body,"id","name");
        lock(m,false);
        String id=Input.id(Input.string(body,"id"));
        db.update("INSERT INTO device(meter_id,id,name) VALUES(?,?,?)",m,id,Input.text(body,"name",80));
        return ResponseEntity.created(URI.create("/api/v1/meters/"+m+"/devices/"+id)).body(device(m,id));
    }
    @PatchMapping(value="/{m}/devices/{d}",consumes="application/json")
    public Device editDevice(@PathVariable String m,@PathVariable String d,@RequestBody JsonNode body) {
        Input.fields(body,"name","archived");
        lock(m,false);
        var old=device(m,d);
        db.update("UPDATE device SET name=?,archived=? WHERE meter_id=? AND id=?",
            body.has("name")?Input.text(body,"name",80):old.name(),
            body.has("archived")?Input.bool(body,"archived"):old.archived(),m,d);
        return device(m,d);
    }
}
