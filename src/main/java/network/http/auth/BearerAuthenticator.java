package network.http.auth;

import com.sun.net.httpserver.Authenticator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;

import java.util.List;

public class BearerAuthenticator extends Authenticator {
    private final JwtTokenService tokenService;

    public BearerAuthenticator(JwtTokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    public Result authenticate(HttpExchange exchange) {
        List<String> headers = exchange.getRequestHeaders().get("Authorization");
        if (headers == null || headers.isEmpty()) {
            return new Failure(401);
        }

        String authorization = headers.getFirst();
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return new Failure(401);
        }

        String token = authorization.substring("Bearer ".length());
        if (!tokenService.isValid(token)) {
            return new Failure(401);
        }

        return new Success(new HttpPrincipal("user", "store"));
    }
}
