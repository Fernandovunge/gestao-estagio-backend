package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.empresas.dto.EmpresaResponse;
import com.insutec.gestao_estagios.empresas.entity.ConviteEmpresa;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.ConviteEmpresaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Monta a ficha de uma empresa (EmpresaResponse), com o convite de ativação se existir. */
@Component
public class RespostasEmpresa {

    private final ConviteEmpresaRepository convites;
    private final AlteracaoEmailConsulta emailPendente;

    public RespostasEmpresa(ConviteEmpresaRepository convites, AlteracaoEmailConsulta emailPendente) {
        this.convites = convites;
        this.emailPendente = emailPendente;
    }

    public EmpresaResponse de(Empresa empresa) {
        return de(empresa, convites.findByEmpresa_Id(empresa.getId()).orElse(null));
    }

    /** Uma página de empresas com os convites lidos numa só consulta. */
    public Page<EmpresaResponse> pagina(Page<Empresa> pagina) {
        List<Long> ids = pagina.getContent().stream().map(Empresa::getId).toList();
        Map<Long, ConviteEmpresa> porEmpresa = ids.isEmpty() ? Map.of()
                : convites.findByEmpresa_IdIn(ids).stream()
                .collect(Collectors.toMap(c -> c.getEmpresa().getId(), c -> c, (a, b) -> a));
        return pagina.map(e -> de(e, porEmpresa.get(e.getId())));
    }

    private EmpresaResponse de(Empresa empresa, ConviteEmpresa convite) {
        Usuario responsavel = empresa.getUsuarioResponsavel();
        Usuario aprovador = empresa.getAprovadaPor();
        boolean contaPorAtivar = empresa.getEstadoAprovacao() == EstadoAprovacaoEmpresa.APROVADA
                && responsavel != null
                && Boolean.TRUE.equals(responsavel.getAlteracaoSenhaObrigatoria());

        return new EmpresaResponse(
                empresa.getId(),
                empresa.getNome(),
                empresa.getNif(),
                empresa.getEmailContacto(),
                empresa.getTelefone(),
                empresa.getEndereco(),
                empresa.getSetorAtividade(),
                empresa.getDescricao(),
                empresa.getEstadoAprovacao(),
                empresa.getContaAtiva(),
                responsavel != null ? responsavel.getEmail() : null,
                aprovador != null ? aprovador.getNomeCompleto() : null,
                empresa.getAprovadaEm(),
                empresa.getCriadoEm(),
                empresa.getAtualizadoEm(),
                contaPorAtivar,
                convite != null && convite.getDataExpiracao() != null
                        ? convite.getDataExpiracao().toInstant()
                        : null,
                empresa.getLocalidade(),
                empresa.getRepresentanteNome(),
                empresa.getRepresentanteCargo(),
                empresa.getWebsite(),
                responsavel == null ? null : emailPendente.pendente(responsavel.getId()).orElse(null)
        );
    }
}
