package org.wattscope;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.wattscope.analytics.Reports;
import org.wattscope.ingestion.*;
import org.wattscope.tariff.Tariffs;
import org.wattscope.web.Failure;
import static org.assertj.core.api.Assertions.*;

class DomainTest {
    static final String START="2025-06-01T16:00:00Z", END="2025-06-02T16:00:00Z";
    static final String CSV="interval_start,avg_power_w\n2025-06-02T07:45:00+08:00,800\n2025-06-02T08:00:00+08:00,1200\n2025-06-02T17:45:00+08:00,400\n2025-06-02T18:00:00+08:00,2000\n";
    static final Interval.Range DAY=Interval.Range.parse(START,END,1);
    static final Instant NOW=Instant.parse("2026-01-01T00:00:00Z");
    static final Tariffs.Period FLAT=new Tariffs.Period(0,1440,"Flat","0.6000");
    static final List<Tariffs.Period> TOU=List.of(new Tariffs.Period(0,480,"Off-peak","0.3000"),
        new Tariffs.Period(480,1080,"Standard","0.6000"), new Tariffs.Period(1080,1320,"Peak","1.2000"),
        new Tariffs.Period(1320,1440,"Standard","0.6000"));

    @Test void modelUsesFrozenKnownValuesAndReproducesSlices() {
        var whole=Interval.Range.parse(START,"2025-06-08T16:00:00Z",7);
        var rows=SimulatorV1.generate(whole,42);
        assertThat(rows).hasSize(672);
        assertThat(rows.subList(0,4)).extracting(Interval::avgPowerW).containsExactly(280,257,260,243);
        assertThat(rows.getLast().avgPowerW()).isEqualTo(238);
        assertThat(Reports.summary(whole,rows,NOW).energyKwh()).isEqualTo("108.20400");
        assertThat(Reports.cost(whole,rows,NOW,"flat",List.of(FLAT)).estimatedCost()).isEqualTo("64.92");
        Instant split=DAY.to();
        assertThat(SimulatorV1.generate(new Interval.Range(whole.from(),split),42)).isEqualTo(rows.subList(0,96));
        assertThat(SimulatorV1.generate(new Interval.Range(split,whole.to()),42)).isEqualTo(rows.subList(96,672));
    }
    @Test void sampleMatchesCoverageAndTariffs() {
        var rows=ReadingCsv.parse(CSV,NOW);
        var summary=Reports.summary(DAY,rows,NOW);
        assertThat(summary.expectedSlots()).isEqualTo(96);
        assertThat(summary.observedSlots()).isEqualTo(4);
        assertThat(summary.energyKwh()).isEqualTo("1.10000");
        assertThat(summary.latest().avgPowerW()).isEqualTo(2000);
        assertThat(Reports.cost(DAY,rows,NOW,"tou",TOU).estimatedCost()).isEqualTo("0.90");
        assertThat(Reports.cost(DAY,rows,NOW,"flat",List.of(FLAT)).estimatedCost()).isEqualTo("0.66");
    }
    @Test void roundsOnlyAfterSummingAndDistinguishesFreeAndEmpty() {
        var rows=List.of(new Interval(DAY.from(),400,"CSV",2),new Interval(DAY.from().plusSeconds(900),400,"CSV",3));
        var fee=Reports.cost(DAY,rows,NOW,"tiny",List.of(new Tariffs.Period(0,1440,"Trial","0.0550")));
        assertThat(fee.costExact()).isEqualTo("0.011000000");
        assertThat(fee.estimatedCost()).isEqualTo("0.01");
        assertThat(Reports.cost(DAY,rows,NOW,"free",List.of(new Tariffs.Period(0,1440,"Free","0.0000"))).estimatedCost()).isEqualTo("0.00");
        assertThat(Reports.cost(DAY,List.of(),NOW,"flat",List.of(FLAT)).estimatedCost()).isNull();
        assertThat(Interval.energy(1).toPlainString()).isEqualTo("0.00025");
        assertThat(Interval.energy(1_000_000).toPlainString()).isEqualTo("250.00000");
    }
    @Test void tariffBoundariesIncludeMidnightAndBothStandardPeriods() {
        var hours=List.of(0,8,18,22);
        var rows=hours.stream().map(h->new Interval(DAY.from().plusSeconds(h*3600L),4000,"CSV",null)).toList();
        var fee=Reports.cost(DAY,rows,NOW,"tou",TOU);
        assertThat(fee.periods()).extracting(Reports.Fee::costExact)
            .containsExactly("0.300000000","0.600000000","1.200000000","0.600000000");
    }
    @Test void bucketsClipAtLocalYearMonthAndLeapDay() {
        for (String start:List.of("2024-02-29T23:45:00+08:00","2024-12-31T23:45:00+08:00")) {
            Instant from=Interval.timestamp(start,false);
            var range=new Interval.Range(from,from.plusSeconds(1800));
            for (String group:List.of("HOUR","DAY","MONTH")) {
                var series=Reports.series(range,List.of(new Interval(from,0,"CSV",2)),NOW,group);
                assertThat(series.items()).extracting(Reports.Bucket::expectedSlots).containsExactly(1,1);
                assertThat(series.items()).extracting(Reports.Bucket::energyKwh).containsExactly("0.00000",null);
            }
        }
        assertThat(Interval.timestamp("2099-12-31T16:00:00Z",true)).isEqualTo(Instant.parse("2099-12-31T16:00:00Z"));
        assertThatThrownBy(()->Interval.timestamp("2099-12-31T16:00:00Z",false)).isInstanceOf(Failure.class);
    }
    @Test void noonDistinguishesMissingFromFuture() {
        Instant noon=DAY.from().plusSeconds(12*3600);
        var rows=SimulatorV1.generate(new Interval.Range(DAY.from(),noon.minusSeconds(900)),0);
        var summary=Reports.summary(DAY,rows,noon);
        assertThat(summary.expectedSlots()).isEqualTo(96);
        assertThat(summary.elapsedSlots()).isEqualTo(48);
        assertThat(summary.observedSlots()).isEqualTo(47);
        assertThat(DAY.elapsed(DAY.from().minusSeconds(1))).isZero();
    }
    @Test void csvAcceptsBomQuotedFieldsAndCrlf() {
        var file=new MockMultipartFile("file",("\uFEFF\"interval_start\",\"avg_power_w\"\r\n\"2025-06-01T16:00:00Z\",\"0\"\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(ReadingCsv.read(file,NOW)).extracting(Interval::avgPowerW).containsExactly(0);
    }
    @ParameterizedTest @ValueSource(strings={"","wrong,header\n2025-01-01T00:00:00Z,0","interval_start,avg_power_w\n",
        "interval_start,avg_power_w\n2025-01-01T00:00:00Z,-1","interval_start,avg_power_w\n2025-01-01T00:00:00Z,1000001",
        "interval_start,avg_power_w\n2025-01-01T00:00:00,100","interval_start,avg_power_w\n2025-01-01T00:02:00Z,400",
        "interval_start,avg_power_w\n2025-01-01T00:00:00.0Z,100","interval_start,avg_power_w\n2026-01-01T00:00:00Z,100",
        "interval_start,avg_power_w\n2025-01-01T00:00:00Z,4\n\n2025-01-01T01:00:00Z,5",
        "interval_start,avg_power_w\n2025-01-01T00:00:00Z,4\n2025-01-01T08:00:00+08:00,4",
        "interval_start,avg_power_w\n\"unterminated"})
    void rejectsInvalidCsv(String csv) { assertThatThrownBy(()->ReadingCsv.parse(csv,NOW)).isInstanceOf(Failure.class); }

    @Test void tariffValidationChecksPartitionsAndDecimals() throws Exception {
        var json=new ObjectMapper();
        var data=json.readTree("[{\"startMin\":0,\"endMin\":480,\"label\":\"A\",\"rate\":\"0\"},{\"startMin\":480,\"endMin\":1440,\"label\":\"B\",\"rate\":\"999.9999\"}]");
        assertThat(Tariffs.parse("TOU",data)).hasSize(2);
        for (int start:List.of(465,495,481)) {
            var copy=data.deepCopy();
            ((com.fasterxml.jackson.databind.node.ObjectNode)copy.get(1)).put("startMin",start);
            assertThatThrownBy(()->Tariffs.parse("TOU",copy)).isInstanceOf(Failure.class);
        }
        for (String invalid:List.of("-1","0.00000","1000","0000.60","1e-2","")) {
            var copy=data.deepCopy();
            ((com.fasterxml.jackson.databind.node.ObjectNode)copy.get(0)).put("rate",invalid);
            assertThatThrownBy(()->Tariffs.parse("TOU",copy)).isInstanceOf(Failure.class);
        }
    }
}
