package com.jia.academy.appregistry.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

class AcademyRequestContextNormalizationTest {
    @Test
    void trimsIdentityValuesAndNormalizesPlatformBeforeRegistryLookup() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        ResponseStatusException notRegistered = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA_APP", " android ", " com.jia.academy.app "));

        // An empty mocked registry produces 404. Reaching that response proves the normalized
        // values passed validation and the resolver attempted the registry lookup.
        assertEquals(HttpStatus.NOT_FOUND, notRegistered.getStatusCode());
        verify(jdbc).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void rejectsWhitespaceOnlyIdentityWithoutQueryingRegistry() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA_APP", "   ", "com.jia.academy.app"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsApplicationIdThatBecomesEmptyAfterTrimming() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA_APP", "ANDROID", "  "));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }
}
