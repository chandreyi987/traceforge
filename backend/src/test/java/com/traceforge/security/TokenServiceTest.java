package com.traceforge;

import com.traceforge.security.TokenService;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class TokenServiceTest {
    private final TokenService tokens = new TokenService("local-test-secret-that-is-longer-than-32-bytes");
    @Test void issuedTokenRoundTripsPrincipal(){UUID user=UUID.randomUUID();String token=tokens.issue(user,"dev@example.test");assertEquals(new TokenService.Principal(user,"dev@example.test"),tokens.verify(token).orElseThrow());}
    @Test void alteredOrMalformedTokensAreRejected(){String token=tokens.issue(UUID.randomUUID(),"dev@example.test");assertTrue(tokens.verify(token+"x").isEmpty());assertTrue(tokens.verify("not-a-token").isEmpty());}
    @Test void shortSecretIsRejected(){assertThrows(IllegalArgumentException.class,()->new TokenService("too-short"));}
}
