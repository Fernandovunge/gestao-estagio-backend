package com.insutec.gestao_estagios.seguranca;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.identity.dto.LoginRequest;
import com.insutec.gestao_estagios.identity.service.AutenticacaoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * A verificação da senha (BCrypt, lenta) não pode correr com uma transação
 * aberta: cada pedido seguraria uma ligação da base e pediria outra para
 * gravar a falha, e uns 10 logins simultâneos esgotariam o pool.
 */
// Sem admin inicial: o PasswordEncoder é falso, e numa base vazia o
// inicializador tentaria criar o admin com um hash nulo.
@SpringBootTest(properties = {
        "app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class LoginSemTransacaoAbertaTest {

    private static final String BASE = "gestao_estagios_it_login_sem_transacao";

    /** Base própria: nunca a de desenvolvimento (ver TestesUsamBaseTemporariaTest). */
    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    private static final String DESCONHECIDO = "teste-sem-transacao@x.ao";
    private static final String EMAIL_CONTA = "teste-sem-transacao-conta@x.ao";

    @Autowired private AutenticacaoService autenticacaoService;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private PasswordEncoder passwordEncoder;

    private final List<Boolean> transacaoAtivaAoVerificar = new ArrayList<>();

    private void registarEstadoAoVerificar() {
        when(passwordEncoder.matches(any(), any())).thenAnswer(inv -> {
            transacaoAtivaAoVerificar.add(TransactionSynchronizationManager.isActualTransactionActive());
            return false;
        });
    }

    @AfterEach
    void limpar() {
        jdbc.update("delete from tentativa_login where identificador in (?, ?)", DESCONHECIDO, EMAIL_CONTA);
        jdbc.update("delete from registo_acesso where identificador in (?, ?)", DESCONHECIDO, EMAIL_CONTA);
        jdbc.update("delete from usuario where email = ?", EMAIL_CONTA);
    }

    @Test
    void loginVerificaSenhaSemTransacaoAberta() {
        registarEstadoAoVerificar();

        assertThatThrownBy(() -> autenticacaoService.autenticar(new LoginRequest(DESCONHECIDO, "qualquer")));

        assertThat(transacaoAtivaAoVerificar).containsExactly(false);
    }

    @Test
    void trocaDeSenhaVerificaSenhaSemTransacaoAberta() {
        registarEstadoAoVerificar();
        Long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, criado_em, atualizado_em)
                values ('Teste', ?, 'hash', true, true, false, now(), now()) returning id
                """, Long.class, EMAIL_CONTA);

        assertThatThrownBy(() -> autenticacaoService.alterarSenha(id, "errada", "NovaSenha#2026"));

        assertThat(transacaoAtivaAoVerificar).containsExactly(false);
    }
}
