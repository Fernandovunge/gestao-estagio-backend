package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.estudantes.dto.CvEnviadoResponse;
import com.insutec.gestao_estagios.shared.armazenamento.ValidadorPdf;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CvService {

    private static final String PASTA = "cv";

    private final EstudanteAtual estudanteAtual;
    private final EstudanteRepository estudanteRepository;
    private final ArmazenamentoFicheiros armazenamento;
    private final MarcadorVetores marcador;

    public CvService(EstudanteAtual estudanteAtual,
                     EstudanteRepository estudanteRepository,
                     ArmazenamentoFicheiros armazenamento,
                     MarcadorVetores marcador) {
        this.estudanteAtual = estudanteAtual;
        this.estudanteRepository = estudanteRepository;
        this.armazenamento = armazenamento;
        this.marcador = marcador;
    }

    /** Guarda o novo CV; o anterior é apagado. */
    @Transactional
    public CvEnviadoResponse enviar(Authentication autenticacao, MultipartFile ficheiro) {
        Estudante estudante = estudanteAtual.obter(autenticacao);
        Ficheiro anterior = estudante.getCv();

        Ficheiro novo = armazenamento.guardarPdf(ficheiro, PASTA, estudante.getUsuario());
        estudante.setCv(novo);
        estudanteRepository.save(estudante);
        marcador.estudante(estudante.getId());

        if (anterior != null) {
            armazenamento.apagar(anterior);
        }
        return CvEnviadoResponse.de(novo, !ValidadorPdf.temTexto(ficheiro));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> descarregarMeu(Authentication autenticacao) {
        return descarregar(estudanteAtual.obter(autenticacao));
    }

    @Transactional
    public void apagarMeu(Authentication autenticacao) {
        Estudante estudante = estudanteAtual.obter(autenticacao);
        Ficheiro cv = cvDe(estudante);
        estudante.setCv(null);
        estudanteRepository.save(estudante);
        marcador.estudante(estudante.getId());
        armazenamento.apagar(cv);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> descarregarDoEstudante(Long estudanteId) {
        Estudante estudante = estudanteRepository.findById(estudanteId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));
        return descarregar(estudante);
    }

    private ResponseEntity<Resource> descarregar(Estudante estudante) {
        Ficheiro cv = cvDe(estudante);
        return RespostaFicheiro.pdf(cv, armazenamento.ler(cv));
    }

    private static Ficheiro cvDe(Estudante estudante) {
        if (estudante.getCv() == null) {
            throw new RecursoNaoEncontradoException("O estudante ainda não enviou o CV.");
        }
        return estudante.getCv();
    }
}
