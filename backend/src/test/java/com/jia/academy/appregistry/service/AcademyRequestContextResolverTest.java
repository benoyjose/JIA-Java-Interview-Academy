package com.jia.academy.appregistry.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class AcademyRequestContextResolverTest {
    @Test
    void rejectsEachPartialIdentityBeforeQueryingTheRegistry() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        ResponseStatusException missingPlatform = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA", null, "com.jia.academy.app"));
        ResponseStatusException missingApplicationId = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA", "ANDROID", " "));
        ResponseStatusException missingAppCode = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("", "ANDROID", "com.jia.academy.app"));

        assertEquals(HttpStatus.BAD_REQUEST, missingPlatform.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, missingApplicationId.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, missingAppCode.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsMalformedIdentityBeforeDatabaseLookup() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        ResponseStatusException invalidAppCode = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("../tenant", "ANDROID", "com.jia.app"));
        ResponseStatusException invalidPlatform = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA_APP", "DESKTOP", "com.jia.app"));
        ResponseStatusException oversizedApplicationId = assertThrows(ResponseStatusException.class,
                () -> resolver.resolve("JIA_APP", "ANDROID", "x".repeat(256)));

        assertEquals(HttpStatus.BAD_REQUEST, invalidAppCode.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, invalidPlatform.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, oversizedApplicationId.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void supportsRegisteredWebAdminApplicationsWithoutAcceptingUnknownPlatforms() {
        assertTrue(AcademyRequestContextResolver.isSupportedPlatform("WEB"));
        assertFalse(AcademyRequestContextResolver.isSupportedPlatform("DESKTOP"));
    }

    @Test
    void allowsCompletelyHeaderlessLegacyRequestDuringMigration() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademyRequestContextResolver resolver = new AcademyRequestContextResolver(jdbc);

        assertNull(resolver.resolve(null, null, null));
        verifyNoInteractions(jdbc);
    }
}
