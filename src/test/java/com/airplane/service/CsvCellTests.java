package com.airplane.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CsvCellTests {
    @Test
    void quotesAndEscapes() {
        assertThat(ReportService.cell("Shah, Meera")).isEqualTo("\"Shah, Meera\"");
        assertThat(ReportService.cell("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(ReportService.cell(null)).isEmpty();
    }

    @Test
    void blocksSpreadsheetFormulas() {
        assertThat(ReportService.cell("=HYPERLINK(\"x\")")).startsWith("\"'=");
        assertThat(ReportService.cell("+91 98765")).startsWith("\"'+");
    }
}
