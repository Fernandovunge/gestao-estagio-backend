package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.cartas.service.EmailCartaEmitida;
import com.insutec.gestao_estagios.cartas.service.EmissaoCartaService;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class EmissaoCartaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_emissao_carta";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private PedidoCartaService pedidos;
    @Autowired private EmissaoCartaService emissao;
    @Autowired private CoordenadorCursoService coordenadores;
    @Autowired private EmailCartaEmitida email;
    @Autowired private NotificacaoRepository notificacoes;
    @Autowired private JdbcTemplate jdbc;

    private DadosCartas d;

    @BeforeEach
    void preparar() {
        d = new DadosCartas(jdbc, coordenadores);
        SecurityContextHolder.getContext().setAuthentication(d.coord);
    }

    private Map<String, Object> linha(long id) {
        return jdbc.queryForMap("select * from pedido_carta where id = ?", id);
    }

    @Test
    void assinarEmite() {
        long id = d.paraAssinar(pedidos, "UNITEL S.A.");
        assertThat(emissao.paraAssinar(d.coord)).extracting(PedidoCartaResponse::id).containsExactly(id);

        PedidoCartaResponse r = emissao.assinar(id, d.coord);

        int ano = LocalDate.now().getYear();
        assertThat(r.estado()).isEqualTo(EstadoCarta.EMITIDA);
        assertThat(r.numero()).matches("CE-" + ano + "-\\d{4}");
        assertThat(r.validaAte()).isEqualTo(LocalDate.parse("2027-07-31"));
        Map<String, Object> l = linha(id);
        assertThat((String) l.get("codigo")).matches("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}");
        assertThat(l.get("pdf_ficheiro_id")).isNotNull();
        assertThat(l.get("signatario_nome")).isEqualTo("Rui Neto");
        assertThat(l.get("curso_nome")).isEqualTo("Engenharia Informática");
        assertThat(jdbc.queryForObject("select email_estado from notificacao where destinatario_id = ? and tipo = 'CARTA_EMITIDA'",
                String.class, d.estudante)).isEqualTo("PENDENTE");
        assertThat(emissao.assinadas(d.coord)).extracting(PedidoCartaResponse::id).containsExactly(id);
        assertThat(emissao.paraAssinar(d.coord)).isEmpty();
    }

    @Test
    void numeracaoPorAno() {
        String primeiro = emissao.assinar(d.paraAssinar(pedidos, "Entidade A"), d.coord).numero();
        String segundo = emissao.assinar(d.paraAssinar(pedidos, "Entidade B"), d.coord).numero();
        int n = Integer.parseInt(primeiro.substring(primeiro.lastIndexOf('-') + 1));
        assertThat(segundo).isEqualTo(primeiro.substring(0, primeiro.lastIndexOf('-') + 1) + String.format("%04d", n + 1));
    }

    @Test
    void assinarSemAssinaturaCarregada() {
        long id = d.paraAssinar(pedidos, "Unitel");
        jdbc.update("update coordenador_curso set assinatura_ficheiro_id = null where usuario_id = ?", d.coordenador);
        assertThatThrownBy(() -> emissao.assinar(id, d.coord)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Carregue a sua assinatura antes de assinar.");
        assertThat(linha(id).get("estado")).isEqualTo("PARA_ASSINATURA");
    }

    @Test
    void outroCursoNaoVe() {
        long id = d.paraAssinar(pedidos, "Unitel");
        long outro = coordenadores.criar(new CoordenadorCursoRequest("Outro", "o" + id + "@dc.ao", null,
                "Coordenador de Gestão", java.util.List.of(d.curso("Gestão"))), d.coordenacao).id();
        Authentication alheio = autenticacao(outro, "COORDENADOR_CURSO");
        assertThat(emissao.paraAssinar(alheio)).isEmpty();
        assertThatThrownBy(() -> emissao.assinar(id, alheio)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> emissao.preVisualizacao(id, alheio)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void devolverVoltaATriagem() {
        long id = d.paraAssinar(pedidos, "Unitel");
        PedidoCartaResponse r = emissao.devolver(id, "O destinatário está incompleto.", d.coord);
        assertThat(r.estado()).isEqualTo(EstadoCarta.PEDIDA);
        assertThat(r.motivo()).isEqualTo("O destinatário está incompleto.");
        assertThat(jdbc.queryForList("select id from notificacao where tipo = 'CARTA_DEVOLVIDA' and destinatario_id = ?", Long.class,
                Long.parseLong(d.coordenacao.getName()))).hasSize(1);
    }

    @Test
    void anular() {
        long id = d.paraAssinar(pedidos, "Unitel");
        emissao.assinar(id, d.coord);
        PedidoCartaResponse r = emissao.anular(id, "Emitida com o destinatário errado.", d.coordenacao);
        assertThat(r.estado()).isEqualTo(EstadoCarta.ANULADA);
        assertThat(jdbc.queryForList("select id from notificacao where tipo = 'CARTA_ANULADA' and destinatario_id = ?", Long.class, d.estudante)).hasSize(1);
        assertThatThrownBy(() -> emissao.anular(id, "outra vez", d.coordenacao)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só se anula uma carta emitida.");
    }

    @Test
    void pdfSoEmitidaEDeQuemPode() {
        long id = d.paraAssinar(pedidos, "UNITEL S.A.");
        assertThatThrownBy(() -> emissao.pdf(id, d.aluno)).isInstanceOf(RegraNegocioException.class).hasMessage("A carta ainda não foi emitida.");
        emissao.assinar(id, d.coord);
        ResponseEntity<byte[]> r = emissao.pdf(id, d.aluno);
        assertThat(new String(r.getBody(), 0, 5)).isEqualTo("%PDF-");
        assertThat(r.getHeaders().getContentDisposition().getFilename()).startsWith("Carta_de_Estagio_UNITEL_S_A_CE-");
        assertThat(emissao.pdf(id, d.coordenacao).getBody()).isEqualTo(r.getBody());
        Authentication outroAluno = autenticacao(d.estudante(d.curso, "Outro"), "ESTUDANTE");
        assertThatThrownBy(() -> emissao.pdf(id, outroAluno)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    @Transactional
    void emailComAnexo() {
        long id = d.paraAssinar(pedidos, "UNITEL S.A.");
        emissao.assinar(id, d.coord);
        Notificacao n = notificacoes.findAll().stream().filter(x -> x.getReferencia() != null && x.getReferencia().equals("carta:" + id)
                && x.getTipo().name().equals("CARTA_EMITIDA")).findFirst().orElseThrow();
        assertThat(email.trata(n.getTipo())).isTrue();
        Email e = email.montar(n);
        assertThat(e.anexos()).hasSize(1);
        assertThat(e.anexos().getFirst().nome()).startsWith("Carta_de_Estagio_UNITEL_S_A_CE-");
        assertThat(new String(e.anexos().getFirst().conteudo(), 0, 5)).isEqualTo("%PDF-");
    }
}
