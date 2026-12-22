package com.insutec.gestao_estagios.painel.controller;

import com.insutec.gestao_estagios.painel.dto.EmpresaPainelResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import com.insutec.gestao_estagios.painel.dto.HistoricoAdminResponse;
import com.insutec.gestao_estagios.painel.historico.HistoricoAdminService;
import org.springframework.web.bind.annotation.RequestParam;
import com.insutec.gestao_estagios.painel.dto.EmailFalhadoResponse;
import com.insutec.gestao_estagios.painel.dto.PainelAdminResponse;
import com.insutec.gestao_estagios.painel.service.PainelAdminService;
import java.util.List;

import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse;
import com.insutec.gestao_estagios.painel.service.PainelCoordenacaoService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/painel")
public class PainelController {

    private final PainelCoordenacaoService coordenacao;
    private final PainelAdminService admin;
    private final HistoricoAdminService historico;

    public PainelController(PainelCoordenacaoService coordenacao, PainelAdminService admin, HistoricoAdminService historico) {
        this.coordenacao = coordenacao;
        this.admin = admin;
        this.historico = historico;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public PainelAdminResponse admin() {
        return admin.resumo();
    }

    @GetMapping("/admin/emails-falhados")
    @PreAuthorize("hasRole('ADMIN')")
    public List<EmailFalhadoResponse> emailsFalhados() {
        return admin.emailsFalhados();
    }

    @GetMapping("/admin/historico")
    @PreAuthorize("hasRole('ADMIN')")
    public HistoricoAdminResponse historico(@RequestParam(defaultValue = "12") int meses) {
        return historico.historico(meses);
    }

    @GetMapping("/coordenacao")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public PainelCoordenacaoResponse coordenacao(Authentication autor) {
        return coordenacao.resumo(autor);
    }

    /** A tabela «Empresas» do painel da coordenação (6 por página). */
    @GetMapping("/coordenacao/empresas")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public Page<EmpresaPainelResponse> empresas(
            @RequestParam(required = false) String termo,
            @RequestParam(required = false) Long anoLetivoId,
            @PageableDefault(size = 6) Pageable pagina,
            Authentication autor) {
        return coordenacao.empresas(termo, anoLetivoId, PageRequest.of(pagina.getPageNumber(),
                Math.min(pagina.getPageSize(), 50)), autor);
    }
}
