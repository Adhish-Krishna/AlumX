package com.alumx.linkedindataextractor.core.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class AlumniRepositoryImplTest {

    @Test
    void escapeLikeEscapesWildcardsAndBackslash() {
        assertThat(AlumniRepositoryImpl.escapeLike("100%_match\\path"))
                .isEqualTo("100\\%\\_match\\\\path");
        assertThat(AlumniRepositoryImpl.containsPattern("  Google_India%  "))
                .isEqualTo("%Google\\_India\\%%");
    }

    @Test
    void tokenizeQueryDeduplicatesAndCapsAtFiveTokens() {
        List<String> tokens = AlumniRepositoryImpl.tokenizeQuery("  google  google engineer 2023 iit bombay extra ");
        assertThat(tokens).containsExactly("google", "engineer", "2023", "iit", "bombay");
    }

    @Test
    void parseYearTokenAcceptsValidFourDigitYearsOnly() {
        assertThat(AlumniRepositoryImpl.parseYearToken("2024")).isEqualTo(2024);
        assertThat(AlumniRepositoryImpl.parseYearToken("1900")).isEqualTo(1900);
        assertThat(AlumniRepositoryImpl.parseYearToken("2100")).isEqualTo(2100);
        assertThat(AlumniRepositoryImpl.parseYearToken("1899")).isNull();
        assertThat(AlumniRepositoryImpl.parseYearToken("2101")).isNull();
        assertThat(AlumniRepositoryImpl.parseYearToken("24")).isNull();
        assertThat(AlumniRepositoryImpl.parseYearToken("2024a")).isNull();
    }
}
