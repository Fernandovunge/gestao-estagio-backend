package com.insutec.gestao_estagios.estagios;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.RelogioAjustavel;
import com.insutec.gestao_estagios.estagios.controller.AtividadeController;
import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeSubmetida;
import com.insutec.gestao_estagios.estagios.service.SubmissaoAtividadeService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.apoio.PdfDeTeste;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** O estagiário entrega cada atividade até ao prazo; depois de submetida não a altera (spec 2026-11-15). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
@RecordApplicationEvents
class SubmissaoAtividadeIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_plano_submissao";
    /** 10/02/2027 às 11:00 em Luanda. */
    static final RelogioAjustavel RELOGIO = new RelogioAjustavel("2027-02-10T10:00:00Z");

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) throws Exception {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        String pasta = Files.createTempDirectory("plano-anexos").toString();
        registo.add("app.storage.dir", () -> pasta);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        RelogioAjustavel relogioDoTeste() {
            return RELOGIO;
        }
    }

    @Autowired private SubmissaoAtividadeService submissoes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private ApplicationEvents eventos;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        RELOGIO.acertar("2027-02-10T10:00:00Z");
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
    }

    private static final byte[] PDF = PdfDeTeste.VALIDO;
    private static final String DESCRICAO = "Escrevi 14 testes unitários para o serviço de autenticação.";

    private static MockMultipartFile pdf(String nome) {
        return new MockMultipartFile("anexos", nome, "application/pdf", PDF);
    }

    @Test
    void submeteNoPrazoComAnexo() {
        long id = dados.atividade(dados.estagio, "Testes", "2027-02-20", "POR_SUBMETER");

        AtividadeDetalheResponse r = submissoes.submeter(id, DESCRICAO, List.of(pdf("cobertura.pdf")), dados.comoEstudante());

        assertThat(r.atividade().estado()).isEqualTo(EstadoAtividade.SUBMETIDA);
        assertThat(r.submissoes()).hasSize(1);
        assertThat(r.submissoes().getFirst().numero()).isEqualTo(1);
        assertThat(r.submissoes().getFirst().anexos()).extracting(a -> a.nome()).containsExactly("cobertura.pdf");
        assertThat(r.historico()).extracting(h -> h.evento()).contains("SUBMETIDA");
        assertThat(eventos.stream(AtividadeSubmetida.class)).hasSize(1);
    }

    @Test
    void prazoAteAs23h59DeLuanda() {
        long hoje = dados.atividade(dados.estagio, "A", "2027-02-10", "POR_SUBMETER");
        long outra = dados.atividade(dados.estagio, "B", "2027-02-10", "POR_SUBMETER");

        RELOGIO.acertar("2027-02-10T22:59:59Z");
        assertThat(submissoes.submeter(hoje, DESCRICAO, List.of(), dados.comoEstudante()).atividade().estado())
                .isEqualTo(EstadoAtividade.SUBMETIDA);

        RELOGIO.acertar("2027-02-10T23:00:01Z");
        assertThatThrownBy(() -> submissoes.submeter(outra, DESCRICAO, List.of(), dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O prazo para submeter esta atividade terminou.");
    }

    @Test
    void naoSubmeteDuasVezes() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        submissoes.submeter(id, DESCRICAO, List.of(), dados.comoEstudante());

        assertThatThrownBy(() -> submissoes.submeter(id, DESCRICAO + " Outra vez.", List.of(), dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Esta atividade não está à espera de entrega.");
    }

    @Test
    void estagioEmPreparacaoNaoAceita() {
        jdbc.update("update estagio set estado = 'EM_PREPARACAO', inicio_efetivo = null where id = ?", dados.estagio);
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");

        // O plano ainda é interno da empresa: para o estudante, a atividade não existe (spec 2026-11-20).
        assertThatThrownBy(() -> submissoes.submeter(id, DESCRICAO, List.of(), dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
    }

    @Test
    void anexoEscondidoAoEstudanteAntesDoInicio() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        long ficheiro = submissoes.submeter(id, DESCRICAO, List.of(pdf("prova.pdf")), dados.comoEstudante())
                .submissoes().getFirst().anexos().getFirst().ficheiroId();
        em.flush();
        jdbc.update("update estagio set estado = 'EM_PREPARACAO', inicio_efetivo = null where id = ?", dados.estagio);
        em.clear();

        assertThatThrownBy(() -> submissoes.anexo(ficheiro, dados.comoEstudante()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Anexo não encontrado.");
        assertThat(submissoes.anexo(ficheiro, dados.comoEmpresa()).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void concluidoAceitaEnquantoOPrazoNaoPassa() {
        jdbc.update("update estagio set estado = 'CONCLUIDO', data_fim = date '2027-02-08' where id = ?", dados.estagio);
        long id = dados.atividade(dados.estagio, "Relatório final", "2027-02-12", "POR_SUBMETER");

        assertThat(submissoes.submeter(id, DESCRICAO, List.of(), dados.comoEstudante()).atividade().estado())
                .isEqualTo(EstadoAtividade.SUBMETIDA);
    }

    @Test
    void maisDeTresAnexosDa400() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        List<MultipartFile> quatro = List.of(pdf("1.pdf"), pdf("2.pdf"), pdf("3.pdf"), pdf("4.pdf"));

        assertThatThrownBy(() -> submissoes.submeter(id, DESCRICAO, quatro, dados.comoEstudante()))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getReason()).isEqualTo("No máximo 3 anexos.");
                });
    }

    @Test
    void descricaoCurtaDa400() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");

        assertThatThrownBy(() -> submissoes.submeter(id, "Feito.", List.of(), dados.comoEstudante()))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex ->
                        assertThat(ex.getReason()).isEqualTo("A descrição deve ter entre 20 e 4000 caracteres."));
    }

    @Test
    void anexoQueNaoEPdfNemImagemDa422() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        var texto = new MockMultipartFile("anexos", "notas.txt", "text/plain", "apenas texto".getBytes());

        assertThatThrownBy(() -> submissoes.submeter(id, DESCRICAO, List.of(texto), dados.comoEstudante()))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O anexo deve ser PDF, PNG ou JPEG.");
    }

    @Test
    void outroEstudanteDa404() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");

        assertThatThrownBy(() -> submissoes.submeter(id, DESCRICAO, List.of(), dados.comoEstudanteExterno()))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Atividade não encontrada.");
    }

    @Test
    void anexoSoParaQuemVeAAtividade() {
        long id = dados.atividade(dados.estagio, "A", "2027-02-20", "POR_SUBMETER");
        long ficheiro = submissoes.submeter(id, DESCRICAO, List.of(pdf("prova.pdf")), dados.comoEstudante())
                .submissoes().getFirst().anexos().getFirst().ficheiroId();
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        Authentication coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        DadosPlano outros = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");

        for (Authentication quem : List.of(dados.comoEstudante(), dados.comoSupervisor(), coordenacao, dados.comoEmpresa())) {
            assertThat(submissoes.anexo(ficheiro, quem).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThatThrownBy(() -> submissoes.anexo(ficheiro, outros.comoEmpresa()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void naoHaRotaParaAlterarUmaEntrega() {
        assertThat(Arrays.stream(AtividadeController.class.getMethods())
                .filter(m -> m.isAnnotationPresent(PutMapping.class))
                .flatMap(m -> Arrays.stream(m.getAnnotation(PutMapping.class).value())))
                // As tarefas (passos) mudam-se por PUT; a atividade e as suas entregas nunca (spec 2026-11-16).
                .noneMatch(rota -> rota.equals("/atividades/{id}") || rota.contains("submiss") || rota.contains("anexo"));
    }
}
