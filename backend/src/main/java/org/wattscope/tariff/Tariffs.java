package org.wattscope.tariff;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.wattscope.ingestion.Interval;
import org.wattscope.metering.Assets.Page;
import org.wattscope.web.*;

@RestController
@RequestMapping("/api/v1/tariffs")
@Transactional
public class Tariffs {
    public record Period(int startMin,int endMin,String label,String rate) {}
    public record Plan(String id,String name,String kind,String currency,String timeZone,List<Period> periods) {}
    private final JdbcTemplate db;
    public Tariffs(JdbcTemplate db) { this.db=db; }

    @GetMapping
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<Plan> list(@RequestParam MultiValueMap<String,String> query) {
        var page=Input.Page.parse(query);
        var ids=db.queryForList("SELECT id FROM tariff_plan ORDER BY id LIMIT ? OFFSET ?",String.class,page.size(),page.offset());
        var plans=ids.stream().map(this::find).toList();
        return new Page<>(plans,page.page(),page.size(),db.queryForObject("SELECT count(*) FROM tariff_plan",Long.class));
    }
    @GetMapping("/{p}")
    public Plan find(@PathVariable String p) {
        var heads=db.query("SELECT name,kind FROM tariff_plan WHERE id=?",(r,i)->new String[]{r.getString(1),r.getString(2)},Input.id(p));
        if (heads.isEmpty()) throw Failure.missing();
        var periods=db.query("SELECT start_min,end_min,label,rate FROM tariff_period WHERE plan_id=? ORDER BY start_min",
                (r,i)->new Period(r.getInt(1),r.getInt(2),r.getString(3),r.getBigDecimal(4).toPlainString()),p);
        return new Plan(p,heads.getFirst()[0],heads.getFirst()[1],"CNY",Interval.ZONE.getId(),periods);
    }
    public static List<Period> parse(String kind,JsonNode data) {
        if (!Set.of("FLAT","TOU").contains(kind)) throw Input.bad("kind");
        if (!data.isArray() || (kind.equals("FLAT") ? data.size()!=1 : data.size()<2 || data.size()>8)) throw Input.bad("periods");
        var result=new ArrayList<Period>();
        int next=0;
        for (var value:data) {
            Input.fields(value,"startMin","endMin","label","rate");
            int start=Input.integer(value,"startMin",0,1425);
            int end=Input.integer(value,"endMin",15,1440);
            if (start!=next || end<=start || end%15!=0) throw Input.bad("periods");
            String raw=Input.string(value,"rate");
            if (!raw.matches("[0-9]{1,3}(\\.[0-9]{1,4})?")) throw Input.bad("rate");
            BigDecimal rate=new BigDecimal(raw).setScale(4);
            if (rate.compareTo(new BigDecimal("999.9999"))>0) throw Input.bad("rate");
            result.add(new Period(start,end,Input.text(value,"label",40),rate.toPlainString()));
            next=end;
        }
        if (next!=1440) throw Input.bad("periods");
        return result;
    }
    @PostMapping(consumes="application/json")
    public ResponseEntity<Plan> create(@RequestBody JsonNode body) {
        Input.fields(body,"id","name","kind","periods");
        String id=Input.id(Input.string(body,"id"));
        String name=Input.text(body,"name",80);
        String kind=Input.string(body,"kind");
        var periods=parse(kind,body.path("periods"));
        db.update("INSERT INTO tariff_plan(id,name,kind) VALUES(?,?,?)",id,name,kind);
        for (var period:periods)
            db.update("INSERT INTO tariff_period(plan_id,start_min,end_min,label,rate) VALUES(?,?,?,?,?)",
                id,period.startMin(),period.endMin(),period.label(),new BigDecimal(period.rate()));
        return ResponseEntity.created(URI.create("/api/v1/tariffs/"+id)).body(find(id));
    }
}
