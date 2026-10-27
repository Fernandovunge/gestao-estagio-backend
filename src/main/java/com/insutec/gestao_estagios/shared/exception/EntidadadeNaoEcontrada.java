package com.insutec.gestao_estagios.shared.exception;

import jakarta.persistence.EntityNotFoundException;

public class EntidadadeNaoEcontrada extends EntityNotFoundException {
    public EntidadadeNaoEcontrada(String message) {
        super(message);
    }
}
