package com.insutec.gestao_estagios.falhas;

import com.insutec.gestao_estagios.falhas.dto.FalhaResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Falhas das tarefas em segundo plano, para a página Serviços do ADMIN (docs/api/falhas.md). */
@RestController
@RequestMapping("/api/admin/falhas")
@PreAuthorize("hasRole('ADMIN')")
public class FalhaController {

    private final FalhasService falhas;

    public FalhaController(FalhasService falhas) {
        this.falhas = falhas;
    }

    @GetMapping
    public List<FalhaResponse> listar(@RequestParam(defaultValue = "false") boolean resolvidas) {
        return falhas.listar(resolvidas);
    }

    @PostMapping("/{id}/resolver")
    public ResponseEntity<Void> resolver(@PathVariable Long id, Authentication autor) {
        falhas.resolver(id, Long.parseLong(autor.getName()));
        return ResponseEntity.noContent().build();
    }
}
