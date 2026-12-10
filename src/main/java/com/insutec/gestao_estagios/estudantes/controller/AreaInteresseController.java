package com.insutec.gestao_estagios.estudantes.controller;

import com.insutec.gestao_estagios.estudantes.dto.AreaResumo;
import com.insutec.gestao_estagios.estudantes.repository.AreaInteresseRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A lista fixa de áreas de interesse, por ordem alfabética (qualquer sessão). */
@RestController
@RequestMapping("/api/areas-interesse")
public class AreaInteresseController {

    private final AreaInteresseRepository areas;

    public AreaInteresseController(AreaInteresseRepository areas) {
        this.areas = areas;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<AreaResumo> listar() {
        return areas.findAllByOrderByNomeAsc().stream().map(a -> new AreaResumo(a.getId(), a.getNome())).toList();
    }
}
