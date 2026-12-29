package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Quem recebe o aviso de um documento obrigatório novo, numa base temporária (o envio fica num falso). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class AvisosDocumentoPedidoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_aviso_documento";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @MockitoBean private NotificacaoService notificacoes;
    @Autowired private AvisosDocumentoPedido ouvinte;
    @Autowired private JdbcTemplate jdbc;

    private long insutec;
    private long curso;
    private long empresa;
    private int seq;

    @BeforeEach
    void limpar() {
        jdbc.execute("truncate notificacao, estagio, candidatura, vaga, documento_estudante, estudante, tipo_documento, empresa, curso restart identity cascade");
        // delete e não truncate: a instituição aponta para o ficheiro do logótipo e o truncate em cascata apagá-la-ia.
        jdbc.update("delete from ficheiro");
        jdbc.update("delete from usuario_papel");
        jdbc.update("delete from usuario");
        insutec = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        curso = jdbc.queryForObject("insert into curso (instituicao_id, nome) values (?, ?) returning id", Long.class, insutec, "EI" + seq++);
        empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values ('Tech Angola', '500', 'rh@t.ao', 'APROVADA', true, now(), now()) returning id""", Long.class);
        clearInvocations(notificacoes);
    }

    private long usuario(boolean ativa, long instituicao) {
        int n = ++seq;
        return jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values (?, ?, 'hash', ?, true, false, ?, now(), now()) returning id""", Long.class, "P" + n, "p" + n + "@x.ao", ativa, instituicao);
    }

    private long estudante(boolean ativa, long instituicao) {
        long id = usuario(ativa, instituicao);
        jdbc.update("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (?, ?, ?, ?)", id, "N" + id, instituicao, curso);
        return id;
    }

    private long tipo(String nome) {
        return tipo(nome, "TODOS");
    }

    private long tipo(String nome, String aplicaA) {
        return jdbc.queryForObject("""
                insert into tipo_documento (instituicao_id, nome, obrigatorio, ativo, aplica_a, criado_em, atualizado_em)
                values (?, ?, true, true, ?, now(), now()) returning id""", Long.class, insutec, nome, aplicaA);
    }

    private void jaAvisado(long estudante, long tipo) {
        jdbc.update("""
                insert into notificacao (destinatario_id, tipo, titulo, mensagem, referencia, criada_em)
                values (?, 'DOCUMENTO_PEDIDO', 't', 'm', ?, now())""", estudante, "tipo-documento:" + tipo);
    }

    private void entregou(long estudante, long tipo) {
        long f = jdbc.queryForObject("""
                insert into ficheiro (nome_original, tipo_conteudo, tamanho_bytes, hash_sha256, caminho_relativo, dono_usuario_id)
                values ('a.pdf', 'application/pdf', 1, ?, ?, ?) returning id""", Long.class, "h" + estudante, "c/" + estudante, estudante);
        jdbc.update("insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id) values (?, ?, ?)", estudante, tipo, f);
    }

    private void estagio(long estudante, String estado) {
        long v = jdbc.queryForObject("""
                insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado, numero_vagas)
                values (?, 'V', 'D', 'A', 'PRESENCIAL', '2027-01-01', 'PUBLICADA', 5) returning id""", Long.class, empresa);
        long c = jdbc.queryForObject("""
                insert into candidatura (vaga_id, estudante_id, estado, submetida_em, atualizada_em)
                values (?, ?, 'CONFIRMADA', now(), now()) returning id""", Long.class, v, estudante);
        jdbc.update("""
                insert into estagio (candidatura_id, estudante_id, vaga_id, empresa_id, estado, confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, ?, ?, now(), now(), now())""", c, estudante, v, empresa, estado);
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Aviso> avisos(Long autor) {
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue().stream().collect(Collectors.toMap(Aviso::destinatarioId, a -> a));
    }

    @Test
    void avisaQuemAindaNaoEntregouComEmailSoParaQuemTemOEstagioEmPreparacao() {
        long t = tipo("Seguro escolar");
        long semEstagio = estudante(true, insutec);
        long preparacao = estudante(true, insutec);
        long emCurso = estudante(true, insutec);
        long jaEntregou = estudante(true, insutec);
        long desativado = estudante(false, insutec);
        long outra = jdbc.queryForObject("insert into instituicao (nome, sigla) values ('Outra', 'OUT') returning id", Long.class);
        long deOutra = estudante(true, outra);
        estagio(preparacao, "EM_PREPARACAO");
        estagio(emCurso, "EM_CURSO");
        entregou(jaEntregou, t);

        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));

        Map<Long, Aviso> a = avisos(99L);
        assertThat(a.keySet()).containsExactlyInAnyOrder(semEstagio, preparacao, emCurso);
        assertThat(a).doesNotContainKeys(jaEntregou, desativado, deOutra);
        assertThat(a.get(preparacao).email()).isTrue();
        assertThat(a.get(semEstagio).email()).isFalse();
        assertThat(a.get(emCurso).email()).isFalse();
        Aviso p = a.get(preparacao);
        assertThat(p.tipo()).isEqualTo(TipoNotificacao.DOCUMENTO_PEDIDO);
        assertThat(p.titulo()).isEqualTo("Documento novo pedido");
        assertThat(p.mensagem()).isEqualTo("A coordenação pede «Seguro escolar». Envie-o em Documentos. O seu estágio só começa depois de o entregar.");
        assertThat(a.get(semEstagio).mensagem()).isEqualTo("A coordenação pede «Seguro escolar». Envie-o em Documentos.");
        assertThat(p.link()).isEqualTo("/estudante/documentos");
        assertThat(p.referencia()).isEqualTo("tipo-documento:" + t);
    }

    @Test
    void tipoQueJaNaoEObrigatorioOuEstaInativoNaoAvisa() {
        long t = tipo("Carta");
        estudante(true, insutec);
        jdbc.update("update tipo_documento set ativo = false where id = ?", t);
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        jdbc.update("update tipo_documento set ativo = true, obrigatorio = false where id = ?", t);
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        verify(notificacoes, never()).notificar(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void soAQuemOTipoSeAplica() {
        long t = tipo("Seguro", "SEM_ESTAGIO");
        long semEstagio = estudante(true, insutec);
        long preparacao = estudante(true, insutec);
        estagio(preparacao, "EM_PREPARACAO");
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        Map<Long, Aviso> a = avisos(99L);
        assertThat(a.keySet()).containsExactly(semEstagio);
        assertThat(a.get(semEstagio).email()).isFalse(); // só quem está em preparação recebe email
    }

    @Test
    void ateAoInicio_emailParaQuemEstaEmPreparacao() {
        long t = tipo("Seguro", "ATE_INICIO");
        long preparacao = estudante(true, insutec);
        long emCurso = estudante(true, insutec);
        estagio(preparacao, "EM_PREPARACAO");
        estagio(emCurso, "EM_CURSO");
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        Map<Long, Aviso> a = avisos(99L);
        assertThat(a.keySet()).containsExactly(preparacao);
        assertThat(a.get(preparacao).email()).isTrue();
    }

    @Test
    void naoRepeteAQuemJaRecebeuEsteAviso() {
        long t = tipo("Seguro");
        long ja = estudante(true, insutec);
        long novo = estudante(true, insutec);
        jaAvisado(ja, t);
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        assertThat(avisos(99L).keySet()).containsExactly(novo);
    }

    @Test
    void ninguemPorAvisar_naoChamaONotificador() {
        long t = tipo("Seguro");
        jaAvisado(estudante(true, insutec), t);
        ouvinte.aoPedirDocumento(new DocumentoObrigatorioPedido(t, 99L));
        verify(notificacoes, never()).notificar(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.any());
    }
}
