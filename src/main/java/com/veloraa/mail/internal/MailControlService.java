package com.veloraa.mail.internal;

import com.veloraa.mail.api.MailControlFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads/writes the single mail-control row (created lazily on first pause). */
@Service
class MailControlService implements MailControlFacade {

    private final MailControlRepository repository;

    MailControlService(MailControlRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean emailsPaused() {
        return repository.findAll().stream().findFirst().map(MailControl::isPaused).orElse(false);
    }

    @Override
    @Transactional
    public void setEmailsPaused(boolean paused) {
        MailControl control = repository.findAll().stream().findFirst().orElseGet(MailControl::new);
        control.setPaused(paused);
        repository.save(control);
    }
}
