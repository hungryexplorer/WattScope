package org.wattscope.ingestion;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.time.*;
import java.util.*;
import org.apache.commons.csv.*;
import org.springframework.web.multipart.MultipartFile;
import org.wattscope.web.Failure;

public final class ReadingCsv {
    private ReadingCsv() {}
    private static final int BYTE_LIMIT=2*1024*1024, ROW_LIMIT=10_000;
    private static final List<String> HEADER=List.of("interval_start","avg_power_w");
    public static Failure limit() { return new Failure(413,"UPLOAD_LIMIT","Maximum 2 MiB or 10,000 data rows."); }
    public static List<Interval> read(MultipartFile file, Instant now) {
        if (file.getSize()>BYTE_LIMIT) throw limit();
        try (var stream=file.getInputStream()) {
            byte[] bytes=stream.readNBytes(BYTE_LIMIT+1);
            if (bytes.length>BYTE_LIMIT) throw limit();
            String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return parse(text.startsWith("\uFEFF") ? text.substring(1) : text,now);
        } catch (IOException e) {
            throw new Failure(422,"CSV_VALIDATION_FAILED","The file could not be read as UTF-8.",Map.of("errors",List.of(),"truncated",false));
        }
    }
    public record Issue(int record,String field,String code) {}
    private static class Issues {
        final List<Issue> list=new ArrayList<>();
        boolean truncated;
        void add(int row,String field,String code) {
            if (list.size()<20) list.add(new Issue(row,field,code));
            else truncated=true;
        }
        void check() {
            if (!list.isEmpty()) throw new Failure(422,"CSV_VALIDATION_FAILED","One or more CSV records are invalid.",
                Map.of("errors",list,"truncated",truncated));
        }
    }
    public static List<Interval> parse(String text, Instant now) {
        var result=new ArrayList<Interval>();
        var starts=new HashSet<Instant>();
        var issues=new Issues();
        int row=0;
        try (var parser=CSVParser.parse(text,CSVFormat.RFC4180)) {
            for (var record : parser) {
                row++;
                if (row==1) {
                    if (!record.toList().equals(HEADER)) issues.add(1,"header","INVALID_HEADER");
                    continue;
                }
                if (row-1>ROW_LIMIT) throw limit();
                if (record.size()!=2) { issues.add(row,"record","EXPECTED_TWO_COLUMNS"); continue; }
                Instant stamp=null;
                try {
                    stamp=Interval.timestamp(record.get(0),false);
                    if (stamp.plusSeconds(900).isAfter(now)) issues.add(row,"interval_start","UNFINISHED_WINDOW");
                    if (!starts.add(stamp)) issues.add(row,"interval_start","DUPLICATE_WINDOW");
                } catch (Failure invalid) { issues.add(row,"interval_start",invalid.code); }
                String raw=record.get(1);
                if (raw.length()>32 || !raw.matches("[0-9]+")) {
                    issues.add(row,"avg_power_w","INVALID_POWER");
                    continue;
                }
                try {
                    int watts=Integer.parseInt(raw);
                    if (watts>1_000_000) throw new NumberFormatException();
                    if (stamp!=null) result.add(new Interval(stamp,watts,"CSV",row));
                } catch (NumberFormatException invalid) { issues.add(row,"avg_power_w","INVALID_POWER"); }
            }
        } catch (IOException | UncheckedIOException invalid) {
            issues.add(row+1,"record","INVALID_CSV");
        }
        if (row<2) issues.add(Math.max(1,row+1),"record","NO_DATA");
        issues.check();
        return result;
    }
}
