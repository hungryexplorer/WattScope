package org.wattscope.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.wattscope.web.*;

@RestController
@RequestMapping("/api/v1/meters/{m}")
public class IngestionApi {
    private final ReadingWriter writer;
    private final Clock clock;
    public IngestionApi(ReadingWriter writer,Clock clock) { this.writer=writer; this.clock=clock; }

    @PostMapping(value="/imports/csv",consumes="multipart/form-data")
    public Map<String,Object> upload(@PathVariable String m,MultipartHttpServletRequest request) {
        var files=request.getMultiFileMap();
        if (files.size()!=1 || files.get("file")==null || files.get("file").size()!=1 || !request.getParameterMap().isEmpty())
            throw new Failure(400,"INVALID_MULTIPART","Provide exactly one multipart file named file.");
        var rows=ReadingCsv.read(files.getFirst("file"),clock.instant());
        return counts(request,writer.insert(m,rows),"CSV");
    }
    @PostMapping(value="/simulations",consumes="application/json")
    public Map<String,Object> simulate(@PathVariable String m,@RequestBody JsonNode body,HttpServletRequest request) {
        Input.fields(body,"from","to","seed");
        var range=Interval.Range.parse(Input.string(body,"from"),Input.string(body,"to"),31);
        int seed=Input.integer(body,"seed",0,Integer.MAX_VALUE);
        if (range.to().isAfter(clock.instant())) throw Failure.invalid("UNFINISHED_WINDOW","Every simulated window must have ended.");
        var response=counts(request,writer.insert(m,SimulatorV1.generate(range,seed)),"SIMULATED");
        response.put("modelVersion","v1");
        return response;
    }
    private Map<String,Object> counts(HttpServletRequest request,ReadingWriter.Counts counts,String source) {
        var result=new LinkedHashMap<String,Object>();
        result.put("received",counts.received());
        result.put("inserted",counts.inserted());
        result.put("skipped",counts.skipped());
        result.put("source",source);
        request.setAttribute("inserted",counts.inserted());
        request.setAttribute("skipped",counts.skipped());
        return result;
    }
}
