package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.EmpresaConviteResponse;
import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.repository.ConviteEmpresaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;

/** O link de ativação que a empresa recebe quando ainda não escolheu a senha (válido 48 horas). */
@Component
public class ConvitesEmpresa {

    static final ZoneId FUSO_ANGOLA = ZoneId.of("Africa/Luanda");
    private static final int VALIDADE_HORAS = 48;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ConviteEmpresaRepository convites;
    private final String urlFrontend;

    public ConvitesEmpresa(ConviteEmpresaRepository convites, @Value("${app.frontend.url}") String urlFrontend) {
        if (urlFrontend == null || urlFrontend.isBlank()) {
            throw new IllegalStateException("A propriedade app.frontend.url é obrigatória.");
        }
        this.convites = convites;
        this.urlFrontend = urlFrontend.trim().replaceAll("/+$", "");
    }

    public EmpresaConviteResponse criar(Empresa empresa) {
        String token = gerarToken();
        ZonedDateTime expiracao = ZonedDateTime.now(FUSO_ANGOLA).plusHours(VALIDADE_HORAS);
        convites.saveAndFlush(new ConviteEmpresa(token, expiracao, empresa));

        String link = urlFrontend + "/ativar-conta?token=" + token;
        return new EmpresaConviteResponse(
                empresa.getId(), empresa.getNome(), empresa.getEmailContacto(), link, expiracao.toInstant());
    }

    /** Um convite antigo deixa de valer (nova aprovação, empresa desativada, email mudado...). */
    public void apagar(Empresa empresa) {
        convites.deleteByEmpresaId(empresa.getId());
    }

    private static String gerarToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
