package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cartas.controller.CoordenadorCursoController;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoResponse;
import com.insutec.gestao_estagios.cartas.service.CartaConfiguracaoService;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class CoordenadorCursoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_coordenador_curso";
    private static final AtomicInteger SEQ = new AtomicInteger();
    /** Os 8 bytes de assinatura de um PNG e pouco mais. */
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private CoordenadorCursoService servico;
    @Autowired private CoordenadorCursoController controlador;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private CartaConfiguracaoService configuracao;

    private long inst, eng, civil, gestao;
    private Authentication coordenacao;

    private long usuario(String papel, long instituicao) {
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                     instituicao_id, criado_em, atualizado_em)
                values ('Coordenação', ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, "c" + SEQ.incrementAndGet() + "@cc.ao", instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private long curso(long instituicao, String nome) {
        return jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, instituicao, nome);
    }

    @BeforeEach
    void preparar() {
        int n = SEQ.incrementAndGet();
        inst = jdbc.queryForObject("insert into instituicao (nome, sigla) values (?, ?) returning id", Long.class, "Inst " + n, "CC" + n);
        eng = curso(inst, "Engenharia Informática");
        civil = curso(inst, "Engenharia Civil");
        gestao = curso(inst, "Gestão de Empresas");
        coordenacao = autenticacao(usuario("INSTITUICAO", inst), "INSTITUICAO");
        SecurityContextHolder.getContext().setAuthentication(coordenacao);
    }

    private ContaCriadaResponse criar(String email, List<Long> cursos) {
        return servico.criar(new CoordenadorCursoRequest("Ana Neto", email, "MSc.", "Coordenadora dos Cursos das Engenharias", cursos),
                coordenacao);
    }

    @Test
    void criaContaComCursos() {
        ContaCriadaResponse r = criar("ana" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng, civil));

        assertThat(r.papel()).isEqualTo("COORDENADOR_CURSO");
        assertThat(r.senhaTemporaria()).isNotBlank();
        CoordenadorCursoResponse c = servico.listar(coordenacao).getFirst();
        assertThat(c.titulo()).isEqualTo("MSc.");
        assertThat(c.cargo()).isEqualTo("Coordenadora dos Cursos das Engenharias");
        assertThat(c.cursos()).extracting(CoordenadorCursoResponse.Curso::nome)
                .containsExactly("Engenharia Civil", "Engenharia Informática");
        assertThat(c.ativo()).isTrue();
        assertThat(c.temAssinatura()).isFalse();
        assertThat(servico.doCurso(eng)).isPresent();
        assertThat(servico.doCurso(gestao)).isEmpty();
    }

    @Test
    void cursoJaTemCoordenador() {
        criar("a" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng));
        assertThatThrownBy(() -> criar("b" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng, gestao)))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("O curso Engenharia Informática já tem coordenador.");
    }

    @Test
    void desativadoLibertaOCurso() {
        long id = criar("a" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng)).id();
        servico.definirAtivo(id, false, coordenacao);
        assertThat(servico.doCurso(eng)).isEmpty();
        criar("b" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng));
        assertThatThrownBy(() -> servico.definirAtivo(id, true, coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("O curso Engenharia Informática já tem coordenador.");
    }

    @Test
    void cursoDeOutraInstituicao() {
        long outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra', ?) returning id", Long.class,
                "OT" + SEQ.incrementAndGet());
        long alheio = curso(outra, "Direito");
        assertThatThrownBy(() -> criar("x" + SEQ.incrementAndGet() + "@insutec.ao", List.of(alheio)))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Curso não encontrado.");
    }

    @Test
    void soCoordenacao() {
        for (String papel : new String[]{"ESTUDANTE", "ORIENTADOR", "COORDENADOR_CURSO", "EMPRESA"}) {
            Authentication a = autenticacao(1, papel);
            SecurityContextHolder.getContext().setAuthentication(a);
            assertThatThrownBy(() -> controlador.listar(a)).isInstanceOf(AuthorizationDeniedException.class);
        }
    }

    @Test
    void assinaturaSoPngEAte1MB() {
        long id = criar("a" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng)).id();
        Authentication coord = autenticacao(id, "COORDENADOR_CURSO");
        SecurityContextHolder.getContext().setAuthentication(coord);

        assertThatThrownBy(() -> controlador.guardarAssinatura(new MockMultipartFile("ficheiro", "a.pdf", "application/pdf",
                "%PDF-1.4".getBytes()), coord)).isInstanceOf(RegraNegocioException.class).hasMessage("A assinatura tem de ser uma imagem PNG.");
        byte[] grande = new byte[1024 * 1024 + 1];
        System.arraycopy(PNG, 0, grande, 0, PNG.length);
        assertThatThrownBy(() -> controlador.guardarAssinatura(new MockMultipartFile("ficheiro", "a.png", "image/png", grande), coord))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));

        controlador.guardarAssinatura(new MockMultipartFile("ficheiro", "a.png", "image/png", PNG), coord);
        assertThat(controlador.me(coord).temAssinatura()).isTrue();
        assertThat(controlador.me(coord).cursos()).extracting(CoordenadorCursoResponse.Curso::nome).containsExactly("Engenharia Informática");
    }

    @Test
    void carimboDaInstituicaoParaAPreVisualizacao() {
        long id = criar("a" + SEQ.incrementAndGet() + "@insutec.ao", List.of(eng)).id();
        Authentication coord = autenticacao(id, "COORDENADOR_CURSO");
        SecurityContextHolder.getContext().setAuthentication(coord);
        assertThatThrownBy(() -> controlador.carimbo(coord))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("A coordenação ainda não carregou o carimbo.");

        configuracao.guardarCarimbo(new MockMultipartFile("ficheiro", "c.png", "image/png", PNG), coordenacao);
        var r = controlador.carimbo(coord);
        assertThat(r.getHeaders().getContentType()).hasToString("image/png");
        assertThat(r.getBody()).isEqualTo(PNG);

        SecurityContextHolder.getContext().setAuthentication(coordenacao);
        assertThatThrownBy(() -> controlador.carimbo(coordenacao)).isInstanceOf(AuthorizationDeniedException.class);
    }
}
