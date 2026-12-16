package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.cliente.ClienteIa;
import com.insutec.gestao_estagios.ia.cliente.IaIndisponivelException;
import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.ia.cliente.IaPedidoRejeitadoException;
import com.insutec.gestao_estagios.ia.cliente.RespostaCv;
import com.insutec.gestao_estagios.ia.cliente.RespostaVetores;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProcessadorVetoresTest {

    private static final String MODELO = "paraphrase-multilingual-MiniLM-L12-v2";
    private static final Instant AGORA = Instant.parse("2026-10-27T10:00:00Z");

    private final IaProperties propriedades = new IaProperties();
    private final RepositorioVetores repositorio = mock(RepositorioVetores.class);
    private final ComposicaoTextos composicao = new ComposicaoTextos();
    private final ClienteIa cliente = mock(ClienteIa.class);
    private final EstudanteRepository estudantes = mock(EstudanteRepository.class);
    private final VagaRepository vagas = mock(VagaRepository.class);
    private final CursoRepository cursos = mock(CursoRepository.class);
    private final ArmazenamentoFicheiros armazenamento = mock(ArmazenamentoFicheiros.class);
    private final ServicoCompatibilidade compatibilidade = mock(ServicoCompatibilidade.class);
    private final FalhasService falhas = mock(FalhasService.class);
    private final ApplicationEventPublisher publicador = mock(ApplicationEventPublisher.class);
    private ProcessadorVetores processador;

    private Estudante estudante;
    private Vaga vaga;

    @BeforeEach
    void preparar() {
        propriedades.setChave("x");
        processador = new ProcessadorVetores(propriedades, repositorio, composicao, cliente, estudantes, vagas,
                cursos, armazenamento, compatibilidade, falhas, publicador, Clock.fixed(AGORA, ZoneOffset.UTC));
        estudante = new Estudante(usuario(5, "a@x.ao", "ESTUDANTE"), "INF5");
        estudante.setId(5L);
        estudante.setResumo("Programador Java.");
        vaga = new Vaga();
        vaga.setId(3L);
        vaga.setTitulo("Estágio Java");
        vaga.setDescricao("Backend.");
        vaga.setAreaFormacao("Informática");
        when(estudantes.findById(5L)).thenReturn(Optional.of(estudante));
        when(vagas.findById(3L)).thenReturn(Optional.of(vaga));
    }

    private static LinhaVetor linha(TipoVetor tipo, long id, String hash, String modelo, int tentativas,
                                    boolean temVetor) {
        return new LinhaVetor(tipo, id, EstadoVetor.PENDENTE, modelo, hash, tentativas, temVetor);
    }

    private static RespostaVetores resposta(String modelo, int dimensao, int quantos) {
        return new RespostaVetores(modelo, dimensao, java.util.Collections.nCopies(quantos, new float[dimensao]));
    }

    @Test
    void semAlteracoesNaoChamaPython() {
        String hash = ComposicaoTextos.hash(composicao.estudante(estudante));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, hash, MODELO, 0, true)));

        assertThat(processador.processarLote()).isEqualTo(1);

        verify(repositorio).marcarAtualizado(TipoVetor.ESTUDANTE, 5L);
        verifyNoInteractions(cliente);
        verify(compatibilidade).atualizarCandidaturasDoEstudante(5L);
    }

    @Test
    void avisaQueACompatibilidadeDoEstudanteMudou() {
        String hash = ComposicaoTextos.hash(composicao.estudante(estudante));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, hash, MODELO, 0, true)));

        processador.processarLote();

        verify(publicador).publishEvent(new CompatibilidadeRecalculada(java.util.Set.of(5L)));
    }

    @Test
    void soVagasNaoAvisamNenhumEstudante() {
        String hash = ComposicaoTextos.hash(composicao.vaga(vaga));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(linha(TipoVetor.VAGA, 3L, hash, MODELO, 0, true)));

        processador.processarLote();

        verifyNoInteractions(publicador);
    }

    @Test
    void modeloDiferenteRecalculaMesmoComHashIgual() {
        String hash = ComposicaoTextos.hash(composicao.estudante(estudante));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, hash, "modelo-antigo", 0, true)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        verify(repositorio).gravarVetor(eq(TipoVetor.ESTUDANTE), eq(5L), any(), eq(MODELO), eq(hash));
    }

    @Test
    void textoVazioMarcaSemTexto() {
        estudante.setResumo(null);
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));

        processador.processarLote();

        verify(repositorio).marcarSemTexto(TipoVetor.ESTUDANTE, 5L, ComposicaoTextos.hash(""));
        verifyNoInteractions(cliente);
        verify(compatibilidade).atualizarCandidaturasDoEstudante(5L);
    }

    @Test
    void gravaVetoresNaOrdem() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false),
                linha(TipoVetor.VAGA, 3L, null, null, 0, false)));
        float[] v1 = new float[384];
        v1[0] = 1;
        float[] v2 = new float[384];
        v2[1] = 1;
        when(cliente.vetores(List.of(composicao.estudante(estudante), composicao.vaga(vaga))))
                .thenReturn(new RespostaVetores(MODELO, 384, List.of(v1, v2)));

        processador.processarLote();

        verify(repositorio).gravarVetor(TipoVetor.ESTUDANTE, 5L, v1, MODELO,
                ComposicaoTextos.hash(composicao.estudante(estudante)));
        verify(repositorio).gravarVetor(TipoVetor.VAGA, 3L, v2, MODELO,
                ComposicaoTextos.hash(composicao.vaga(vaga)));
        verify(compatibilidade).atualizarCandidaturasDaVaga(3L);
    }

    @Test
    void pythonIndisponivelPropagaSemContarTentativas() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaIndisponivelException("ligação recusada", null));

        assertThatThrownBy(() -> processador.processarLote()).isInstanceOf(IaIndisponivelException.class);
        verify(repositorio, never()).registarFalha(any(), any(Long.class), any(Integer.class), any(), any(), any());
    }

    @Test
    void rejeicaoContaTentativaComEsperaCrescente() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 2, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verify(repositorio).registarFalha(eq(TipoVetor.VAGA), eq(3L), eq(3), eq(AGORA.plusSeconds(80)),
                eq(EstadoVetor.PENDENTE), anyString());
        verify(compatibilidade, never()).atualizarCandidaturasDaVaga(3L);
    }

    @Test
    void esperaNuncaPassaDeDezMinutos() {
        propriedades.setMaxTentativas(20);
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 9, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verify(repositorio).registarFalha(eq(TipoVetor.VAGA), eq(3L), eq(10), eq(AGORA.plusSeconds(600)),
                eq(EstadoVetor.PENDENTE), anyString());
    }

    @Test
    void quintaFalhaPassaAErro() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 4, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verify(repositorio).registarFalha(eq(TipoVetor.VAGA), eq(3L), eq(5), any(), eq(EstadoVetor.ERRO),
                eq("HTTP 422: inválido"));
    }

    @Test
    void esgotarTentativasRegistaFalhaIaVetor() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 4, false),
                linha(TipoVetor.VAGA, 3L, null, null, 4, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verify(falhas).registar(TipoFalha.IA_VETOR, "estudante:5",
                "Vetor do estudante " + estudante.getUsuario().getNomeCompleto(), "HTTP 422: inválido");
        verify(falhas).registar(TipoFalha.IA_VETOR, "vaga:3", "Vetor da vaga «Estágio Java»", "HTTP 422: inválido");
    }

    @Test
    void falhaQueAindaVaiSerRepetidaNaoRegista() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verifyNoInteractions(falhas);
    }

    @Test
    void entidadeDesconhecidaUsaOId() {
        assertThat(processador.descrever(TipoVetor.CURSO, 99L)).isEqualTo("Vetor CURSO #99");
    }

    @Test
    void modeloErradoNaoGrava() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta("outro", 384, 1));

        assertThatThrownBy(() -> processador.processarLote()).isInstanceOf(IllegalStateException.class);
        verify(repositorio, never()).gravarVetor(any(), any(Long.class), any(), any(), any());
    }

    @Test
    void dimensaoErradaNaoGrava() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.VAGA, 3L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 768, 1));

        assertThatThrownBy(() -> processador.processarLote()).isInstanceOf(IllegalStateException.class);
    }

    private Ficheiro ficheiro(long id) {
        Ficheiro f = new Ficheiro();
        f.setId(id);
        f.setNomeOriginal("cv.pdf");
        return f;
    }

    @Test
    void cvNovoExtraiTexto() {
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        when(armazenamento.ler(cv)).thenReturn(new ByteArrayResource(new byte[]{1, 2}));
        when(cliente.textoCv(new byte[]{1, 2}, "cv.pdf")).thenReturn(cv("Spring Boot"));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        assertThat(estudante.getCvTexto()).isEqualTo("Spring Boot");
        assertThat(estudante.getCvTextoLegivel()).isTrue();
        assertThat(estudante.getCvPareceCv()).isTrue();
        assertThat(estudante.getCvTextoFicheiro()).isSameAs(cv);
        verify(cliente).vetores(List.of("Programador Java.\nSpring Boot"));
    }

    private static RespostaCv cv(String texto) {
        return new RespostaCv(texto, 1, true, true, 0.1, List.of("formação", "experiência", "email"));
    }

    @Test
    void documentoQueNaoPareceCvNaoConta() {
        // Ex.: um orçamento enviado no lugar do CV fazia subir a semelhança com as vagas de informática.
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        when(armazenamento.ler(cv)).thenReturn(new ByteArrayResource(new byte[]{1, 2}));
        when(cliente.textoCv(new byte[]{1, 2}, "cv.pdf")).thenReturn(
                new RespostaCv("ORÇAMENTO - SERVIÇOS WEB", 1, true, false, -0.03, List.of("perfil")));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        assertThat(estudante.getCvTexto()).isNull();
        assertThat(estudante.getCvTextoLegivel()).isTrue();
        assertThat(estudante.getCvPareceCv()).isFalse();
        assertThat(estudante.getCvTextoFicheiro()).isSameAs(cv);
        verify(cliente).vetores(List.of("Programador Java."));
    }

    @Test
    void servicoDeIaAntigoNaoMarcaOCvComoOutroDocumento() {
        // 2026-12-12: o backend arrancou com a V35 antes do serviço de IA novo; o serviço antigo não diz
        // se o PDF parece um CV, e os CVs verdadeiros ficaram todos marcados como «não parece CV».
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        when(armazenamento.ler(cv)).thenReturn(new ByteArrayResource(new byte[]{1, 2}));
        when(cliente.textoCv(new byte[]{1, 2}, "cv.pdf")).thenReturn(new RespostaCv("Spring Boot", 1, true, null, null, null));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));

        assertThatThrownBy(() -> processador.processarLote()).isInstanceOf(IaIndisponivelException.class)
                .hasMessageContaining("atualize");
        assertThat(estudante.getCvPareceCv()).isNull();
        assertThat(estudante.getCvTextoFicheiro()).isNull();
        verify(cliente, never()).vetores(anyList());
    }

    @Test
    void textoDoCvSemCaracteresNulosNemDeControlo() {
        // O PostgreSQL recusa \u0000 num texto ("invalid byte sequence for encoding UTF8: 0x00"):
        // a gravação falhava, o lote era desfeito e o vetor do estudante ficava pendente para sempre.
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        when(armazenamento.ler(cv)).thenReturn(new ByteArrayResource(new byte[]{1, 2}));
        when(cliente.textoCv(new byte[]{1, 2}, "cv.pdf"))
                .thenReturn(cv("Intro\u0000du\u0007ção\nJava\tSpring\r\nSQL\u001F"));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        assertThat(estudante.getCvTexto()).isEqualTo("Introdução\nJava\tSpring\r\nSQL");
    }

    @Test
    void cvJaExtraidoNaoChamaDeNovo() {
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        estudante.setCvTextoFicheiro(cv);
        estudante.setCvTexto("Spring Boot");
        estudante.setCvTextoLegivel(true);
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        verify(cliente, never()).textoCv(any(), any());
    }

    @Test
    void cvIlegivel422SegueSemTexto() {
        Ficheiro cv = ficheiro(9);
        estudante.setCv(cv);
        when(armazenamento.ler(cv)).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(cliente.textoCv(any(), any())).thenThrow(new IaPedidoRejeitadoException(422, "ilegível"));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        assertThat(estudante.getCvTexto()).isNull();
        assertThat(estudante.getCvTextoLegivel()).isFalse();
        assertThat(estudante.getCvPareceCv()).isNull();
        assertThat(estudante.getCvTextoFicheiro()).isSameAs(cv);
        verify(cliente).vetores(List.of("Programador Java."));
    }

    @Test
    void cvRemovidoLimpaTexto() {
        estudante.setCvTextoFicheiro(ficheiro(9));
        estudante.setCvTexto("texto antigo");
        estudante.setCvTextoLegivel(true);
        estudante.setCvPareceCv(true);
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false)));
        when(cliente.vetores(anyList())).thenReturn(resposta(MODELO, 384, 1));

        processador.processarLote();

        assertThat(estudante.getCvTexto()).isNull();
        assertThat(estudante.getCvTextoLegivel()).isNull();
        assertThat(estudante.getCvPareceCv()).isNull();
        assertThat(estudante.getCvTextoFicheiro()).isNull();
        verify(cliente).vetores(List.of("Programador Java."));
    }

    @Test
    void entidadeApagadaRemoveLinha() {
        when(cursos.findById(8L)).thenReturn(Optional.empty());
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.CURSO, 8L, null, null, 0, false)));

        processador.processarLote();

        verify(repositorio).apagar(TipoVetor.CURSO, 8L);
        verifyNoInteractions(cliente);
    }

    @Test
    void cursoEAreaUsamOsSeusTextos() {
        Curso curso = new Curso();
        curso.setId(8L);
        curso.setNome("Enfermagem");
        when(cursos.findById(8L)).thenReturn(Optional.of(curso));
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.CURSO, 8L, null, null, 0, false),
                linha(TipoVetor.VAGA_AREA, 3L, null, null, 0, false)));
        when(cliente.vetores(List.of("Enfermagem", "Informática"))).thenReturn(resposta(MODELO, 384, 2));

        processador.processarLote();

        verify(repositorio).gravarVetor(eq(TipoVetor.CURSO), eq(8L), any(), eq(MODELO), any());
        verify(repositorio).gravarVetor(eq(TipoVetor.VAGA_AREA), eq(3L), any(), eq(MODELO), any());
    }

    @Test
    void semPendentesNaoFazNada() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of());
        assertThat(processador.processarLote()).isZero();
        verifyNoInteractions(cliente);
    }

    @Test
    void loteRecusadoRepeteUmAUmESoFalhaOCulpado() {
        when(repositorio.reservarPendentes(20)).thenReturn(List.of(
                linha(TipoVetor.ESTUDANTE, 5L, null, null, 0, false),
                linha(TipoVetor.VAGA, 3L, null, null, 1, false)));
        String textoEstudante = composicao.estudante(estudante);
        String textoVaga = composicao.vaga(vaga);
        when(cliente.vetores(List.of(textoEstudante, textoVaga)))
                .thenThrow(new IaPedidoRejeitadoException(422, "inválido"));
        when(cliente.vetores(List.of(textoEstudante))).thenReturn(resposta(MODELO, 384, 1));
        when(cliente.vetores(List.of(textoVaga))).thenThrow(new IaPedidoRejeitadoException(422, "inválido"));

        processador.processarLote();

        verify(repositorio).gravarVetor(eq(TipoVetor.ESTUDANTE), eq(5L), any(), eq(MODELO), any());
        verify(compatibilidade).atualizarCandidaturasDoEstudante(5L);
        verify(repositorio).registarFalha(eq(TipoVetor.VAGA), eq(3L), eq(2), any(), eq(EstadoVetor.PENDENTE),
                anyString());
        verify(repositorio, never()).registarFalha(eq(TipoVetor.ESTUDANTE), any(Long.class), any(Integer.class),
                any(), any(), any());
    }

    @Test
    void vetoresDeOutroModeloVoltamAPendentes() {
        processador.reverOutrosModelos();
        verify(repositorio).marcarOutrosModelosPendentes(MODELO);
    }
}
