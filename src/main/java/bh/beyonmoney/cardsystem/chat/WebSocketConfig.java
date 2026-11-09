package bh.beyonmoney.cardsystem.chat;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer
{

    private final ChatSocketHandler handler;

    public WebSocketConfig(ChatSocketHandler handler) {
        this.handler = handler;
    }
//transfer employee like that
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/chat/ws/*", "/agent/ws/*");
    }
}
