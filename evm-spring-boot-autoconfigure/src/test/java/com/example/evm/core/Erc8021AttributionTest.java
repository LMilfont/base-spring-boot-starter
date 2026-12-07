package com.example.evm.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Erc8021AttributionTest {

    private static final String CALLDATA = "0xa9059cbb"
            + "0000000000000000000000001111111111111111111111111111111111111111"
            + "00000000000000000000000000000000000000000000000000000000000f4240";

    private static final String DEFAULT_CODE_SUFFIX = "62635f693665366b78797a" + "0b" + "00"
            + "80218021802180218021802180218021";

    @Test
    void appendsTheDefaultBaseBuilderCodeSuffix() {
        String attributed = Erc8021Attribution.append(CALLDATA, "bc_i6e6kxyz");

        assertThat(attributed).isEqualTo(CALLDATA + DEFAULT_CODE_SUFFIX);
    }

    @Test
    void encodesTheSuffixLayoutExpectedByErc8021() {
        String attributed = Erc8021Attribution.append(CALLDATA, "bc_i6e6kxyz");
        String suffix = attributed.substring(CALLDATA.length());

        assertThat(suffix).hasSize(58);
        assertThat(suffix).endsWith(Erc8021Attribution.MARKER);
        assertThat(suffix.substring(0, 22)).isEqualTo("62635f693665366b78797a");
        assertThat(suffix.substring(22, 24)).isEqualTo("0b");
        assertThat(suffix.substring(24, 26)).isEqualTo("00");
    }

    @Test
    void leavesCalldataUnchangedForABlankBuilderCode() {
        assertThat(Erc8021Attribution.append(CALLDATA, "")).isEqualTo(CALLDATA);
        assertThat(Erc8021Attribution.append(CALLDATA, "   ")).isEqualTo(CALLDATA);
        assertThat(Erc8021Attribution.append(CALLDATA, null)).isEqualTo(CALLDATA);
    }

    @Test
    void rejectsBuilderCodesThatAreNotPrintableAscii() {
        assertThatThrownBy(() -> Erc8021Attribution.append(CALLDATA, "bc_caf\u00e9"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("printable ASCII");
    }

    @Test
    void rejectsBuilderCodesLongerThanOneLengthByte() {
        String tooLong = "a".repeat(256);

        assertThatThrownBy(() -> Erc8021Attribution.append(CALLDATA, tooLong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("255");
    }
}
