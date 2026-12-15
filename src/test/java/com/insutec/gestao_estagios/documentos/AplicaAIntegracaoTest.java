package com.insutec.gestao_estagios.documentos;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.documentos.dto.DocumentoSituacaoResponse;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.documentos.service.DocumentoEstudanteService;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A situação documental e as listas respeitam a quem se aplica cada tipo obrigatório.
 * "documentosValidados" é o que decide o início automático do estágio (Pendencias).
 */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class AplicaAIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_aplica_a";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private DocumentacaoService documentacao;
    @Autowired private DocumentoEstudanteService documentos;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ConsultasPainel consultas;

    private long inst;
    private long bi;
    private int seq;

    @BeforeEach
    void preparar() {
        inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        bi = tipo("BI", true, "TODOS");
    }

    private long tipo(String nome, boolean obrigatorio, String aplicaA) {
        return jdbc.queryForObject("""
                insert into tipo_documento (instituicao_id, nome, obrigatorio, ativo, aplica_a, criado_em, atualizado_em)
                values (?, ?, ?, true, ?, now(), now()) returning id""", Long.class, inst, nome, obrigatorio, aplicaA);
    }

    /** Estudante com o BI validado e, se dado, um estágio nesse estado. */
    private long estudante(String estadoEstagio) {
        int n = ++seq;
        long id = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class, "E" + n, "aa" + n + "@x.ao", inst);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (?, ?, ?)", id, "A" + id, inst);
        entregou(id, bi, "VALIDADO");
        if (estadoEstagio != null) {
            long empresa = jdbc.queryForObject("""
                    insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                    values (?, ?, 'e@x.ao', 'EXTERNA', false, now(), now()) returning id""", Long.class, "Emp" + id, "N" + id);
            jdbc.update("""
                    insert into estagio (estudante_id, empresa_id, externo, estado, confirmado_em, criado_em, atualizado_em)
                    values (?, ?, true, ?, now(), now(), now())""", id, empresa, estadoEstagio);
        }
        return id;
    }

    private void entregou(long estudante, long tipo, String estado) {
        long f = jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('a.pdf', 'application/pdf', 1, ?, ?, ?) returning id""", Long.class, "h" + estudante + "-" + tipo, "c/" + estudante + "/" + tipo, estudante);
        jdbc.update("insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id, estado) values (?, ?, ?, ?)",
                estudante, tipo, f, estado);
    }

    private List<String> nomes(long estudante) {
        return documentos.listarDoEstudante(estudante).stream().map(DocumentoSituacaoResponse::tipoNome).toList();
    }

    @Test
    void soSemEstagio_contaParaCandidatarMasNaoTravaQuemTemEstagio() {
        tipo("Seguro", true, "SEM_ESTAGIO");
        SituacaoDocumental sem = documentacao.situacao(estudante(null));
        assertThat(sem.podeCandidatar()).isFalse();
        assertThat(sem.obrigatoriosEmFalta()).containsExactly("Seguro");
        SituacaoDocumental prep = documentacao.situacao(estudante("EM_PREPARACAO"));
        assertThat(prep.documentosValidados()).isTrue();
        assertThat(prep.obrigatoriosEmFalta()).isEmpty();
        assertThat(documentacao.situacao(estudante("EM_CURSO")).obrigatoriosEmFalta()).isEmpty();
    }

    @Test
    void ateAoInicio_travaQuemEstaEmPreparacaoMasNaoQuemJaComecou() {
        tipo("Seguro", true, "ATE_INICIO");
        assertThat(documentacao.situacao(estudante(null)).podeCandidatar()).isFalse();
        SituacaoDocumental prep = documentacao.situacao(estudante("EM_PREPARACAO"));
        assertThat(prep.documentosValidados()).isFalse();
        assertThat(prep.obrigatoriosEmFalta()).containsExactly("Seguro");
        assertThat(documentacao.situacao(estudante("EM_CURSO")).documentosValidados()).isTrue();
        assertThat(documentacao.situacao(estudante("CONCLUIDO")).obrigatoriosEmFalta()).isEmpty();
    }

    @Test
    void todos_aplicaSeAQualquerFase() {
        tipo("Seguro", true, "TODOS");
        for (String fase : new String[] {null, "EM_PREPARACAO", "EM_CURSO", "CONCLUIDO"}) {
            assertThat(documentacao.situacao(estudante(fase)).obrigatoriosEmFalta()).as(String.valueOf(fase)).containsExactly("Seguro");
        }
    }

    @Test
    void interrompido_contaComoSemEstagio() {
        tipo("Seguro", true, "SEM_ESTAGIO");
        assertThat(documentacao.situacao(estudante("INTERROMPIDO")).obrigatoriosEmFalta()).containsExactly("Seguro");
    }

    @Test
    void lista_semOTipoQueNaoSeAplica_salvoSeJaFoiEntregue() {
        long seguro = tipo("Seguro", true, "ATE_INICIO");
        assertThat(nomes(estudante(null))).contains("BI", "Seguro");
        assertThat(nomes(estudante("EM_CURSO"))).containsExactly("BI");
        long jaEntregou = estudante("EM_CURSO");
        entregou(jaEntregou, seguro, "VALIDADO");
        assertThat(nomes(jaEntregou)).containsExactly("BI", "Seguro");
    }

    @Test
    void opcional_naoMudaComAQuemSeAplica() {
        tipo("Carta", false, "SEM_ESTAGIO");
        long emCurso = estudante("EM_CURSO");
        assertThat(nomes(emCurso)).contains("Carta");
        assertThat(documentacao.situacao(emCurso).documentosValidados()).isTrue();
    }

    @Test
    void aptos_ignoramOTipoQueNaoSeAplica() {
        long seguro = tipo("Seguro", true, "SEM_ESTAGIO");
        long curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, 'Aptos') returning id", Long.class, inst);
        long semSeguro = estudante(null);
        long emCurso = estudante("EM_CURSO");
        long comSeguro = estudante(null);
        entregou(comSeguro, seguro, "PENDENTE");
        jdbc.update("update estudante set curso_id = ? where usuario_id in (?, ?, ?)", curso, semSeguro, emCurso, comSeguro);
        assertThat(consultas.aptosPorCurso(inst)).containsEntry(curso, 2L); // emCurso (Seguro não se aplica) e comSeguro
    }

    @Test
    void entregueQueDeixouDeSeAplicar_apareceComoNaoObrigatorio() {
        long seguro = tipo("Seguro", true, "SEM_ESTAGIO");
        long e = estudante("EM_PREPARACAO");
        entregou(e, seguro, "REJEITADO");
        DocumentoSituacaoResponse item = documentos.listarDoEstudante(e).stream()
                .filter(t -> t.tipoNome().equals("Seguro")).findFirst().orElseThrow();
        assertThat(item.obrigatorio()).isFalse(); // continua visível, mas já não é pedido a este estudante
        assertThat(documentacao.situacao(e).documentosValidados()).isTrue();
    }
}
