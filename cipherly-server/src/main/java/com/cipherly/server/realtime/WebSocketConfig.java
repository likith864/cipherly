package com.cipherly.server.realtime;

import com.cipherly.common.realtime.Destinations;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompDestinationGuard destinationGuard;
    private final TokenExpiryCloser tokenExpiryCloser;

    public WebSocketConfig(StompDestinationGuard destinationGuard, TokenExpiryCloser tokenExpiryCloser) {
        this.destinationGuard = destinationGuard;
        this.tokenExpiryCloser = tokenExpiryCloser;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(Destinations.ENDPOINT);
        // Handle each client's frames one at a time, in the order sent. Without this, Spring uses a
        // thread pool, so two quick messages can be saved in the wrong order, and a SEND can run
        // before the SUBSCRIBE sent ahead of it.
        registry.setPreserveReceiveOrder(true);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Frames sent to /app/... go to @MessageMapping methods.
        registry.setApplicationDestinationPrefixes("/app");
        // An in-memory broker delivers to /queue/...; /user/queue/... reaches only one user's connections.
        registry.enableSimpleBroker("/queue");
        registry.setUserDestinationPrefix("/user");
        // Deliver each user's frames in the order they were published. Otherwise a key share could
        // arrive after the message it unlocks, which then couldn't be decrypted yet.
        registry.setPreservePublishOrder(true);
    }

    /** Wraps every connection so it is closed when its access token expires. */
    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(tokenExpiryCloser);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(destinationGuard);
    }
}
