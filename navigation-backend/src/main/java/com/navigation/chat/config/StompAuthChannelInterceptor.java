package com.navigation.chat.config;

import com.navigation.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Authenticates the STOMP CONNECT frame from its {@code Authorization: Bearer <jwt>} header and
 * binds the resulting principal to the WebSocket session, so downstream messaging knows the user.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

  private final JwtService jwtService;

  @Override
  public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
      String bearer = accessor.getFirstNativeHeader("Authorization");
      if (bearer != null && bearer.startsWith("Bearer ")) {
        Claims claims = jwtService.parse(bearer.substring(7));
        @SuppressWarnings("unchecked")
        List<String> authorities = (List<String>) claims.getOrDefault("authorities", List.of());
        var granted = authorities.stream()
            .filter(Objects::nonNull)
            .map(SimpleGrantedAuthority::new)
            .toList();
        accessor.setUser(new UsernamePasswordAuthenticationToken(claims.getSubject(), null, granted));
      }
    }
    return message;
  }
}
