package bh.beyonmoney.cardsystem.listener;

import bh.beyonmoney.cardsystem.service.LoginAttemptService;


import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component   //register and listen for events
public class LoginEventListener {
    private final LoginAttemptService service;
    public LoginEventListener(LoginAttemptService service)
    {
        this.service = service;
    }

    @EventListener
    public void onFailure(AuthenticationFailureBadCredentialsEvent event)
    {
        service.recordFailure(event.getAuthentication().getName());
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event)
    {
        service.recordSuccess(event.getAuthentication().getName());
    }
}
