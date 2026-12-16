package com.seathold.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.Key;

@Component
public class AuthFilter implements GlobalFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger(AuthFilter.class);

    private final Key key;

    public AuthFilter(@Value("${seathold.jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest req = exchange.getRequest();

        // never trust identity headers coming from outside
        ServerHttpRequest.Builder builder = req.mutate().headers(h -> {
            h.remove("X-User-Id");
            h.remove("X-User-Role");
        });

        if (req.getMethod() == HttpMethod.OPTIONS || isPublic(req)) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(exchange);
        }
        try {
            Claims c = Jwts.parserBuilder().setSigningKey(key).build()
                    .parseClaimsJws(auth.substring(7)).getBody();
            builder.header("X-User-Id", c.getSubject());
            builder.header("X-User-Role", String.valueOf(c.get("role")));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Rejected token: {}", e.getMessage());
            return reject(exchange);
        }
        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    private boolean isPublic(ServerHttpRequest req) {
        String p = req.getPath().value();
        HttpMethod m = req.getMethod();
        if (m == HttpMethod.POST && (p.equals("/api/users/register") || p.equals("/api/users/login"))) {
            return true;
        }
        // payment provider webhooks: no JWT is available to a PSP; they are authenticated by the
        // provider signature instead. ONLY the callback is public - every other /api/payments/**
        // route still requires a valid token.
        if (m == HttpMethod.POST && p.startsWith("/api/payments/callback/")) {
            return true;
        }
        // browsing: the list and one event's details, but NOT the seat map
        return m == HttpMethod.GET && (p.equals("/api/events") || p.matches("/api/events/\\d+")
                || p.matches("/api/events/\\d+/reviews")
                || p.matches("/api/waitlist/events/\\d+/queue"));
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = "{\"code\":40101,\"message\":\"Unauthorized\",\"data\":null}"
                .getBytes(StandardCharsets.UTF_8);
        DataBuffer buf = exchange.getResponse().bufferFactory().wrap(body);
        return exchange.getResponse().writeWith(Mono.just(buf));
    }

    @Override
    public int getOrder() {
        return -1;   // run before the routing filters
    }
}
