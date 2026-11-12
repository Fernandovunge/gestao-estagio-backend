package com.insutec.gestao_estagios.documentos.service;

import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest;
import com.insutec.gestao_estagios.documentos.dto.TipoDocumentoResponse;
import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TipoDocumentoServiceTest {

    @Mock private TipoDocumentoRepository tipoRepository;
    @Mock private ContaService contaService;
    @Mock private org.springframework.context.ApplicationEventPublisher eventos;
    @InjectMocks private TipoDocumentoService tipoService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");

    static TipoDocumento tipo(long id, String nome, boolean obrigatorio, boolean ativo, Instituicao inst) {
        TipoDocumento tipo = new TipoDocumento();
        tipo.setId(id);
        tipo.setNome(nome);
        tipo.setObrigatorio(obrigatorio);
        tipo.setAtivo(ativo);
        tipo.setInstituicao(inst);
        return tipo;
    }

    @Test
    void estudanteSoVeTiposAtivos() {
        Authentication aluno = autenticacao(10, "ESTUDANTE");
        when(contaService.instituicaoDoAutor(aluno)).thenReturn(insutec);
        when(tipoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(1L))
                .thenReturn(List.of(tipo(1, "Declaração de frequência", true, true, insutec)));

        List<TipoDocumentoResponse> tipos = tipoService.listar(aluno);

        assertThat(tipos).extracting(TipoDocumentoResponse::nome).containsExactly("Declaração de frequência");
        verify(tipoRepository, never()).findByInstituicao_IdOrderByNome(1L);
    }

    @Test
    void coordenacaoVeTambemInativos() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.findByInstituicao_IdOrderByNome(1L)).thenReturn(List.of(
                tipo(1, "A", true, true, insutec), tipo(2, "B", false, false, insutec)));

        assertThat(tipoService.listar(coordenacao)).hasSize(2);
    }

    @Test
    void criarComNomeRepetidoLancaDuplicado() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.existsByInstituicao_IdAndNomeIgnoreCase(1L, "Declaração com notas"))
                .thenReturn(true);

        assertThatThrownBy(() -> tipoService.criar(
                new TipoDocumentoRequest(" Declaração com notas ", null, true, null, null, null), coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class);
    }

    @Test
    void postSemVisivelFicaFalse() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.save(org.mockito.ArgumentMatchers.any(TipoDocumento.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        TipoDocumentoResponse r = tipoService.criar(new TipoDocumentoRequest("BI", null, true, null, null, null), coordenacao);

        assertThat(r.visivelParaEmpresa()).isFalse();
    }

    @Test
    void putSemVisivelMantemValor() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        TipoDocumento notas = tipo(2, "Declaração com notas", true, true, insutec);
        notas.setVisivelParaEmpresa(true);
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.findByIdAndInstituicao_Id(2L, 1L)).thenReturn(java.util.Optional.of(notas));
        when(tipoRepository.save(notas)).thenReturn(notas);

        TipoDocumentoResponse r = tipoService.atualizar(2L,
                new TipoDocumentoRequest("Declaração com notas", "Nova descrição", true, null, null, null), coordenacao);

        assertThat(r.visivelParaEmpresa()).isTrue();
        assertThat(r.descricao()).isEqualTo("Nova descrição");
    }

    @Test
    void putComVisivelFalseRetiraVisibilidade() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        TipoDocumento notas = tipo(2, "Declaração com notas", true, true, insutec);
        notas.setVisivelParaEmpresa(true);
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.findByIdAndInstituicao_Id(2L, 1L)).thenReturn(java.util.Optional.of(notas));
        when(tipoRepository.save(notas)).thenReturn(notas);

        assertThat(tipoService.atualizar(2L,
                new TipoDocumentoRequest("Declaração com notas", null, true, false, null, null), coordenacao)
                .visivelParaEmpresa()).isFalse();
    }

    @Test
    void criarSemOrigemFicaEstudanteComValidacao() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.save(org.mockito.ArgumentMatchers.any(TipoDocumento.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        TipoDocumentoResponse r = tipoService.criar(
                new TipoDocumentoRequest("Carta", null, false, null, null, null), coordenacao);

        assertThat(r.origem()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.ESTUDANTE);
        assertThat(r.exigeValidacao()).isTrue();
    }

    @Test
    void criarInstitucionalGuardaExigeValidacaoFalse() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.save(org.mockito.ArgumentMatchers.any(TipoDocumento.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        TipoDocumentoResponse r = tipoService.criar(new TipoDocumentoRequest("Declaração com notas", null, true, true,
                com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO, true), coordenacao);

        assertThat(r.origem()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
        assertThat(r.exigeValidacao()).isFalse();
    }

    @Test
    void mudarOrigemPermite() {
        Authentication coordenacao = autenticacao(3, "INSTITUICAO");
        TipoDocumento notas = tipo(2, "Declaração com notas", true, true, insutec);
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        when(tipoRepository.findByIdAndInstituicao_Id(2L, 1L)).thenReturn(java.util.Optional.of(notas));
        when(tipoRepository.save(notas)).thenReturn(notas);

        TipoDocumentoResponse r = tipoService.atualizar(2L, new TipoDocumentoRequest("Declaração com notas", null, true, null,
                com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO, null), coordenacao);

        assertThat(r.origem()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.OrigemDocumento.INSTITUICAO);
    }

    // ── Aviso aos estudantes quando um documento passa a ser pedido ──

    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    private com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest pedido(String nome, boolean obrigatorio) {
        return new com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest(nome, null, obrigatorio, null, null, null);
    }

    private void comoCoordenacao() {
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        org.mockito.Mockito.lenient().when(tipoRepository.save(org.mockito.ArgumentMatchers.any())).thenAnswer(a -> {
            TipoDocumento t = a.getArgument(0);
            if (t.getId() == null) t.setId(40L);
            return t;
        });
    }

    @Test
    void criarObrigatorioAvisaOsEstudantes() {
        comoCoordenacao();
        tipoService.criar(pedido("Seguro escolar", true), coordenacao);
        verify(eventos).publishEvent(new com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido(40L, 3L));
    }

    @Test
    void criarOpcionalNaoAvisa() {
        comoCoordenacao();
        tipoService.criar(pedido("Carta", false), coordenacao);
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void passarAObrigatorioAvisa() {
        comoCoordenacao();
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(tipo(7, "Carta", false, true, insutec)));
        tipoService.atualizar(7L, pedido("Carta", true), coordenacao);
        verify(eventos).publishEvent(new com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido(7L, 3L));
    }

    @Test
    void editarUmObrigatorioNaoVoltaAAvisar() {
        comoCoordenacao();
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(tipo(7, "BI", true, true, insutec)));
        tipoService.atualizar(7L, pedido("Bilhete de identidade", true), coordenacao);
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void obrigatorioInativoNaoAvisaAteSerReativado() {
        comoCoordenacao();
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(tipo(7, "Carta", false, false, insutec)));
        tipoService.atualizar(7L, pedido("Carta", true), coordenacao);
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
        tipoService.definirAtivo(7L, true, coordenacao);
        verify(eventos).publishEvent(new com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido(7L, 3L));
    }

    @Test
    void desativarNaoAvisa() {
        comoCoordenacao();
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(tipo(7, "BI", true, true, insutec)));
        tipoService.definirAtivo(7L, false, coordenacao);
        tipoService.definirAtivo(7L, true, coordenacao);
        verify(eventos).publishEvent(new com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido(7L, 3L));
    }

    // ── A quem se aplica ──

    private com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest comAplicaA(String nome, com.insutec.gestao_estagios.documentos.entity.AplicaA aplicaA) {
        return new com.insutec.gestao_estagios.documentos.dto.TipoDocumentoRequest(nome, null, true, null, null, null, aplicaA);
    }

    @Test
    void guardaAQuemSeAplica() {
        comoCoordenacao();
        var r = tipoService.criar(comAplicaA("Seguro", com.insutec.gestao_estagios.documentos.entity.AplicaA.SEM_ESTAGIO), coordenacao);
        assertThat(r.aplicaA()).isEqualTo(com.insutec.gestao_estagios.documentos.entity.AplicaA.SEM_ESTAGIO);
    }

    @Test
    void omitidoAoCriarFicaTodosEAoEditarMantem() {
        comoCoordenacao();
        assertThat(tipoService.criar(pedido("Seguro", true), coordenacao).aplicaA())
                .isEqualTo(com.insutec.gestao_estagios.documentos.entity.AplicaA.TODOS);
        TipoDocumento t = tipo(7, "Carta", true, true, insutec);
        t.setAplicaA(com.insutec.gestao_estagios.documentos.entity.AplicaA.ATE_INICIO);
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(t));
        assertThat(tipoService.atualizar(7L, pedido("Carta", true), coordenacao).aplicaA())
                .isEqualTo(com.insutec.gestao_estagios.documentos.entity.AplicaA.ATE_INICIO);
    }

    @Test
    void alargarAQuemSeAplicaAvisa_estreitarNao() {
        comoCoordenacao();
        TipoDocumento t = tipo(7, "Seguro", true, true, insutec);
        t.setAplicaA(com.insutec.gestao_estagios.documentos.entity.AplicaA.SEM_ESTAGIO);
        when(tipoRepository.findByIdAndInstituicao_Id(7L, 1L)).thenReturn(java.util.Optional.of(t));
        tipoService.atualizar(7L, comAplicaA("Seguro", com.insutec.gestao_estagios.documentos.entity.AplicaA.SEM_ESTAGIO), coordenacao);
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
        tipoService.atualizar(7L, comAplicaA("Seguro", com.insutec.gestao_estagios.documentos.entity.AplicaA.TODOS), coordenacao);
        verify(eventos).publishEvent(new com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido(7L, 3L));
        tipoService.atualizar(7L, comAplicaA("Seguro", com.insutec.gestao_estagios.documentos.entity.AplicaA.ATE_INICIO), coordenacao);
        verify(eventos, org.mockito.Mockito.times(1)).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }
}
