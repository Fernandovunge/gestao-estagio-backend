package com.insutec.gestao_estagios.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class CredenciasIncorretas extends ResponseStatusException {
    public CredenciasIncorretas(HttpStatus status, String message) {
        super(status,message);
    }
}
