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
                new TipoDocumentoRequest(" Declaração com notas ", null, true), coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class);
    }
}
