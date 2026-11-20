
package com.insutec.gestao_estagios.config;

import com.insutec.gestao_estagios.shared.seguranca.PoliticaSenha;

import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

@Component
public class InicializadorAdministrador implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(InicializadorAdministrador.class);

    private final UsuarioRepository usuarioRepository;
    private final PapelRepository papelRepository;
    private final PasswordEncoder passwordEncoder;

    private final String nome;
    private final String email;
    private final String senha;

    public InicializadorAdministrador(
            UsuarioRepository usuarioRepository,
            PapelRepository papelRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-admin.nome:}") String nome,
            @Value("${app.bootstrap-admin.email:}") String email,
            @Value("${app.bootstrap-admin.senha:}") String senha) {

        this.usuarioRepository = usuarioRepository;
        this.papelRepository = papelRepository;
        this.passwordEncoder = passwordEncoder;
        this.nome = nome;
        this.email = email;
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean nomeConfigurado = temValor(nome);
        boolean emailConfigurado = temValor(email);
        boolean senhaConfigurada = temValor(senha);

        if (!nomeConfigurado && !emailConfigurado && !senhaConfigurada) {
            log.info("Bootstrap do administrador não configurado.");
            return;
        }

        if (!nomeConfigurado || !emailConfigurado || !senhaConfigurada) {
            throw new IllegalStateException(
                    "Configure as três variáveis do administrador inicial: "
                            + "nome, email e senha.");
        }

        String nomeNormalizado = nome.trim();
        String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);

        if (nomeNormalizado.length() > 150) {
            throw new IllegalStateException(
                    "O nome do administrador não pode exceder 150 caracteres.");
        }

        if (emailNormalizado.length() > 254
                || !emailNormalizado.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalStateException(
                    "O email configurado para o administrador não é válido.");
        }

        // A mesma regra da senha forte de todas as contas de gestão (spec 2026-11-20); a senha nunca vai para o log.
        java.util.Optional<String> erro = new PoliticaSenha()
                .erro(senha, PoliticaSenha.MINIMO_GESTAO, nomeNormalizado, emailNormalizado);
        if (erro.isEmpty() && senha.getBytes(StandardCharsets.UTF_8).length > PoliticaSenha.MAXIMO) {
            erro = java.util.Optional.of("A senha não pode exceder 72 bytes em UTF-8.");
        }
        if (erro.isPresent()) {
            log.error("A senha inicial do ADMIN não cumpre a política: {} Conta não criada.", erro.get());
            return;
        }

        if (usuarioRepository.existsByPapeis_Nome("ADMIN")) {
            log.info("Já existe um administrador. Bootstrap ignorado.");
            return;
        }

        if (usuarioRepository.existsByEmail(emailNormalizado)) {
            log.warn(
                    "O email configurado já pertence a uma conta. "
                            + "Nenhuma conta foi alterada.");
            return;
        }

        Papel papelAdmin = papelRepository.findByNome("ADMIN")
                .orElseThrow(() -> new IllegalStateException(
                        "O papel ADMIN não existe na tabela papel."));

        Usuario administrador = new Usuario();
        administrador.setNomeCompleto(nomeNormalizado);
        administrador.setEmail(emailNormalizado);
        administrador.setHashSenha(passwordEncoder.encode(senha));
        administrador.setContaAtiva(true);
        administrador.setContaNaoBloqueada(true);
        administrador.setAlteracaoSenhaObrigatoria(true);
        administrador.setPapeis(Set.of(papelAdmin));

        usuarioRepository.save(administrador);

        log.info("Conta inicial de administrador criada com sucesso.");
    }

    private boolean temValor(String valor) {
        return valor != null && !valor.isBlank();
    }
}
