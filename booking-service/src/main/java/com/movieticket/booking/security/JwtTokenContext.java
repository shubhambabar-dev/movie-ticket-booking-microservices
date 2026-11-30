package com.movieticket.booking.security;

/**
 * Holds the incoming Bearer JWT per servlet request thread for Feign propagation.
 */
public final class JwtTokenContext {

    private static final ThreadLocal<String> TOKEN_HOLDER = new ThreadLocal<>();

    private JwtTokenContext() {
    }

    public static void setToken(String bearerToken) {
        TOKEN_HOLDER.set(bearerToken);
    }

    public static String getToken() {
        return TOKEN_HOLDER.get();
    }

    public static void clear() {
        TOKEN_HOLDER.remove();
    }
}
