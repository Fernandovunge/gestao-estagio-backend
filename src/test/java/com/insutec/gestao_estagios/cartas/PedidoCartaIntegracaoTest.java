package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.service.CartaConfiguracaoService;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class PedidoCartaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_pedido_carta";
    private static final AtomicInteger SEQ = new AtomicInteger();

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
    @Autowired private CoordenadorCursoService coordenadores;
    @Autowired private CartaConfiguracaoService configuracao;
    @Autowired private JdbcTemplate jdbc;

    private long inst, curso, outroCurso, orientador, estudante;
    private Authentication coordenacao, aluno;

    private long usuario(String papel, Long instituicao, String nome) {
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada, alteracao_senha_obrigatoria,
                                     instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id
                """, Long.class, nome, "p" + SEQ.incrementAndGet() + "@pc.ao", instituicao);
        jdbc.update("insert into usuario_papel (usuario_id, papel_id) select ?, id from papel where nome = ?", id, papel);
        return id;
    }

    private long estudante(Long cursoId) {
        long id = usuario("ESTUDANTE", inst, "Ana Lemos");
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)", id, "N" + id, inst, cursoId);
        return id;
    }

    /** Coordenador ativo do curso, com assinatura carregada. */
    private long coordenadorCom(long cursoId, boolean comAssinatura) {
        long id = coordenadores.criar(new CoordenadorCursoRequest("Rui Neto", "r" + SEQ.incrementAndGet() + "@pc.ao", "MSc.",
                "Coordenador dos Cursos das Engenharias", List.of(cursoId)), coordenacao).id();
        if (comAssinatura) {
            Authentication c = autenticacao(id, "COORDENADOR_CURSO");
            coordenadores.guardarAssinatura(new MockMultipartFile("ficheiro", "a.png", "image/png", CoordenadorCursoIntegracaoTest.PNG), c);
        }
        return id;
    }

    @BeforeEach
    void preparar() {
        int n = SEQ.incrementAndGet();
        inst = jdbc.queryForObject("insert into instituicao (nome, sigla) values (?, ?) returning id", Long.class, "Inst " + n, "PC" + n);
        curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Engenharia Informática') returning id", Long.class, inst);
        outroCurso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Gestão de Empresas') returning id", Long.class, inst);
        jdbc.update("insert into ano_letivo (instituicao_id, designacao, inicio, fim, ativo) values (?, '2026/2027', '2026-09-01', '2027-07-31', true)", inst);
        coordenacao = autenticacao(usuario("INSTITUICAO", inst, "Coordenação"), "INSTITUICAO");
        orientador = usuario("ORIENTADOR", inst, "Luís Almeida");
        jdbc.update("insert into orientador (usuario_id) values (?)", orientador);
        estudante = estudante(curso);
        aluno = autenticacao(estudante, "ESTUDANTE");
        SecurityContextHolder.getContext().setAuthentication(aluno);
    }

    private PedidoCartaResponse pedir(String entidade) {
        return pedidos.pedir(new PedidoCartaRequest(entidade, "Departamento de Tecnologias da Informação", null), aluno);
    }

    private List<Long> avisos(long usuario, String tipo) {
        return jdbc.queryForList("select id from notificacao where destinatario_id = ? and tipo = ?", Long.class, usuario, tipo);
    }

    @Test
    void pedirCriaEAvisaACoordenacao() {
        PedidoCartaResponse r = pedir("Unitel, S.A.");
        assertThat(r.estado()).isEqualTo(EstadoCarta.PEDIDA);
        assertThat(r.entidade()).isEqualTo("Unitel, S.A.");
        assertThat(pedidos.minhas(aluno)).hasSize(1);
        long coord = Long.parseLong(coordenacao.getName());
        assertThat(avisos(coord, "CARTA_PEDIDA")).hasSize(1);
    }

    @Test
    void semCurso() {
        aluno = autenticacao(estudante(null), "ESTUDANTE");
        assertThatThrownBy(() -> pedir("Unitel")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Defina o seu curso no perfil antes de pedir uma carta.");
    }

    @Test
    void comEstagioEmCurso() {
        long empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values ('E', ?, ?, 'EXTERNA', true, now(), now()) returning id""", Long.class, "54" + SEQ.incrementAndGet(), "e" + SEQ.get() + "@x.ao");
        jdbc.update("""
                insert into estagio (estudante_id, empresa_id, estado, externo, confirmado_em, criado_em, atualizado_em)
                values (?, ?, 'EM_CURSO', true, now(), now(), now())""", estudante, empresa);
        assertThatThrownBy(() -> pedir("Unitel")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já tem um estágio em curso ou em preparação.");
    }

    @Test
    void documentacaoEmFalta() {
        jdbc.update("insert into tipo_documento (instituicao_id, nome, obrigatorio) values (?, 'Bilhete de identidade', true)", inst);
        assertThatThrownBy(() -> pedir("Unitel")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("A sua documentação não permite pedir a carta: em falta: Bilhete de identidade.");
    }

    @Test
    void semAnoLetivoAtivo() {
        jdbc.update("update ano_letivo set ativo = false where instituicao_id = ?", inst);
        assertThatThrownBy(() -> pedir("Unitel")).isInstanceOf(RegraNegocioException.class).hasMessage("Não há ano letivo ativo.");
    }

    @Test
    void limiteCinco() {
        for (int i = 0; i < 5; i++) pedir("Entidade " + i);
        assertThatThrownBy(() -> pedir("Entidade 5")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Atingiu o limite de 5 pedidos de carta em curso.");
        pedidos.cancelar(pedidos.minhas(aluno).getFirst().id(), aluno);
        assertThat(pedir("Entidade 5").estado()).isEqualTo(EstadoCarta.PEDIDA);
    }

    @Test
    void mesmaEntidadeSemAcentos() {
        pedir("Unitel, S.A.");
        assertThatThrownBy(() -> pedir("unitel s.a.")).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já tem um pedido de carta para esta entidade.");
        assertThatThrownBy(() -> pedir("UNÍTEL SA")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void triarEscolheOrientadorEAvisa() {
        long coord = coordenadorCom(curso, true);
        PedidoCartaResponse p = pedir("Unitel");

        PedidoCartaResponse r = pedidos.triar(p.id(), orientador, coordenacao);

        assertThat(r.estado()).isEqualTo(EstadoCarta.PARA_ASSINATURA);
        assertThat(r.orientador().nome()).isEqualTo("Luís Almeida");
        assertThat(avisos(coord, "CARTA_PARA_ASSINAR")).hasSize(1);
        assertThat(avisos(estudante, "CARTA_EM_ASSINATURA")).hasSize(1);
        assertThat(pedidos.listar(EstadoCarta.PARA_ASSINATURA, PageRequest.of(0, 10), coordenacao).getContent()).hasSize(1);
    }

    @Test
    void triarOrientadorDeOutraInstituicao404() {
        coordenadorCom(curso, true);
        long outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra', ?) returning id", Long.class, "OX" + SEQ.incrementAndGet());
        long alheio = usuario("ORIENTADOR", outra, "Alheio");
        jdbc.update("insert into orientador (usuario_id) values (?)", alheio);
        long id = pedir("Unitel").id();
        assertThatThrownBy(() -> pedidos.triar(id, alheio, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Orientador não encontrado.");
    }

    @Test
    void triarSemCoordenadorComAssinatura() {
        long id = pedir("Unitel").id();
        assertThatThrownBy(() -> pedidos.triar(id, orientador, coordenacao)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("O curso Engenharia Informática não tem coordenador com assinatura carregada.");
        coordenadorCom(curso, false);
        assertThatThrownBy(() -> pedidos.triar(id, orientador, coordenacao)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recusarComMotivo() {
        long id = pedir("Unitel").id();
        PedidoCartaResponse r = pedidos.recusar(id, "Entidade já tem parceria: use as vagas do sistema.", coordenacao);
        assertThat(r.estado()).isEqualTo(EstadoCarta.RECUSADA);
        assertThat(r.motivo()).isEqualTo("Entidade já tem parceria: use as vagas do sistema.");
        assertThat(avisos(estudante, "CARTA_RECUSADA")).hasSize(1);
        assertThatThrownBy(() -> pedidos.triar(id, orientador, coordenacao)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Este pedido já não está por triar.");
    }

    @Test
    void cancelarSoOProprio() {
        long id = pedir("Unitel").id();
        Authentication outro = autenticacao(estudante(curso), "ESTUDANTE");
        assertThatThrownBy(() -> pedidos.cancelar(id, outro)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThat(pedidos.cancelar(id, aluno).estado()).isEqualTo(EstadoCarta.CANCELADA);
    }

    @Test
    void outraInstituicaoNaoVe() {
        long id = pedir("Unitel").id();
        long outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra2', ?) returning id", Long.class, "OY" + SEQ.incrementAndGet());
        Authentication alheia = autenticacao(usuario("INSTITUICAO", outra, "Outra coordenação"), "INSTITUICAO");
        assertThat(pedidos.listar(null, PageRequest.of(0, 10), alheia).getContent()).isEmpty();
        assertThatThrownBy(() -> pedidos.recusar(id, "x", alheia)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void configuracaoGravaTextoERecusaCampoDesconhecido() {
        assertThatThrownBy(() -> configuracao.gravarTexto("Olá {nome}.", coordenacao)).isInstanceOf(ResponseStatusException.class);
        assertThat(configuracao.gravarTexto("Texto novo com {curso}.", coordenacao).texto()).isEqualTo("Texto novo com {curso}.");
        assertThat(configuracao.texto(inst)).isEqualTo("Texto novo com {curso}.");
        assertThatThrownBy(() -> configuracao.guardarCarimbo(new MockMultipartFile("ficheiro", "c.pdf", "application/pdf", "%PDF".getBytes()),
                coordenacao)).isInstanceOf(RegraNegocioException.class).hasMessage("O carimbo tem de ser uma imagem PNG.");
        assertThat(configuracao.guardarCarimbo(new MockMultipartFile("ficheiro", "c.png", "image/png", CoordenadorCursoIntegracaoTest.PNG),
                coordenacao).temCarimbo()).isTrue();
    }

    @Test
    void removerOCarimbo_apagaOFicheiroEAsProximasCartasSaemSemEle() {
        configuracao.guardarCarimbo(new MockMultipartFile("ficheiro", "c.png", "image/png", CoordenadorCursoIntegracaoTest.PNG), coordenacao);
        Long ficheiro = jdbc.queryForObject("select carimbo_ficheiro_id from carta_configuracao where instituicao_id = ?", Long.class, inst);

        assertThat(configuracao.removerCarimbo(coordenacao).temCarimbo()).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from ficheiro where id = ?", Integer.class, ficheiro)).isZero();
        assertThat(configuracao.imagens(inst)[0]).isNull();
        assertThatThrownBy(() -> configuracao.imagem("carimbo", coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Ainda não carregou o carimbo.");
        // Sem carimbo, remover outra vez não falha.
        assertThat(configuracao.removerCarimbo(coordenacao).temCarimbo()).isFalse();
    }

    @Test
    void configuracaoDaOTextoInicialAInstituicaoEAsImagens() {
        var r = configuracao.obter(coordenacao);
        assertThat(r.textoInicial()).isEqualTo(CartaConfiguracaoService.TEXTO_INICIAL);
        Map<String, Object> i = jdbc.queryForMap("select nome, sigla from instituicao where id = ?", inst);
        assertThat(r.instituicao()).isEqualTo(i.get("nome") + " (" + i.get("sigla") + ")");
        assertThatThrownBy(() -> configuracao.imagem("carimbo", coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Ainda não carregou o carimbo.");
        // O logótipo já não é da carta: é o da instituição (LogotipoIntegracaoTest).
        assertThatThrownBy(() -> configuracao.imagem("logotipo", coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
