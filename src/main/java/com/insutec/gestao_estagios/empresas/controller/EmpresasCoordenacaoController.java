package com.insutec.gestao_estagios.empresas.controller;

import com.insutec.gestao_estagios.empresas.dto.EmpresaCoordResponse;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.service.EmpresasCoordenacaoService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/** A lista de empresas da coordenação (só consulta), com os números do ano letivo ativo e os cartões. */
@RestController
@RequestMapping("/api/empresas/coordenacao")
@PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
public class EmpresasCoordenacaoController {

    private final EmpresasCoordenacaoService servico;

    public EmpresasCoordenacaoController(EmpresasCoordenacaoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public Page<EmpresaCoordResponse> listar(@RequestParam(required = false) String termo,
                                             @RequestParam(required = false) EstadoAprovacaoEmpresa estado,
                                             @RequestParam(defaultValue = "false") boolean comEstagiarios,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "10") int size,
                                             Authentication autor) {
        return servico.listar(new EmpresasCoordenacaoService.Filtro(termo, estado, comEstagiarios),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)), autor);
    }

    /** Todas as empresas (id e nome), por nome, para o filtro «Empresa» das outras listas. */
    @GetMapping("/nomes")
    public List<EmpresasCoordenacaoService.Nome> nomes() {
        return servico.nomes();
    }

    @GetMapping("/contagens")
    public EmpresasCoordenacaoService.Contagens contagens(@RequestParam(required = false) String termo,
                                                          @RequestParam(required = false) EstadoAprovacaoEmpresa estado,
                                                          @RequestParam(defaultValue = "false") boolean comEstagiarios,
                                                          Authentication autor) {
        return servico.contagens(new EmpresasCoordenacaoService.Filtro(termo, estado, comEstagiarios), autor);
    }
}
