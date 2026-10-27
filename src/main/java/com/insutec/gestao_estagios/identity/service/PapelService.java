package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.identity.entity.Papel;
import com.insutec.gestao_estagios.identity.repository.PapelRepository;
import com.insutec.gestao_estagios.shared.exception.EntidadadeNaoEcontrada;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional(readOnly =true)
public class PapelService {

    private PapelRepository papelRepository;

    public PapelService(PapelRepository papelRepository){
        this.papelRepository = papelRepository;
    }

    public List<Papel> listarTodos(){
        return this.papelRepository.findAll();
    }

    public Papel buscarPapelPorId(Long id) {
        if(id == null || id <= 0){
            throw new IllegalArgumentException("O identifcicador do papel deve ser válido");
        }
        return papelRepository.findById(id).orElseThrow(
                () -> new EntidadadeNaoEcontrada(("Papel com identificador " + id + " não foi encontrado")));
    }

    public Papel buscarPapelPeloNome(String nome){
        if(nome.equals(null) || nome.isBlank()){
            throw new IllegalArgumentException("O papel é obrigatório");
        }

        String nomeNormalizado = nome.toUpperCase(Locale.ROOT);
        return this.papelRepository.findByNome(nomeNormalizado)
                .orElseThrow(() -> new EntidadadeNaoEcontrada("Papel com o nome "+ nomeNormalizado + " não foi encontrado"));
    }

    public List<Papel> filtrarPorNome(String nome){
        if(nome.equals(null) || nome.isBlank()){
            throw new IllegalArgumentException("O papel é obrigatório");
        }
        return this.papelRepository.filtrarPapelPorNome(nome);
    }
}
