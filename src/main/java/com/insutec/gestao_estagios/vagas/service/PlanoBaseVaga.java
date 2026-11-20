package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloFase;
import com.insutec.gestao_estagios.estagios.repository.PlanoModeloRepository;
import com.insutec.gestao_estagios.estagios.service.ConsistenciaPlano;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.PlanoBaseResumo;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * O Plano Base escolhido pela empresa para a vaga (spec 2026-11-16 §3, revista a 2026-11-20): é interno. O
 * candidato não o vê e trocá-lo não é alteração crítica; serve para o plano ser aplicado sozinho ao estágio.
 */
@Service
public class PlanoBaseVaga {

    static final String INVALIDO = "Escolha um Plano Base ativo e completo da sua empresa.";

    private final EdicaoVagaService edicao;
    private final VagaService vagas;
    private final PlanoModeloRepository modelos;

    public PlanoBaseVaga(EdicaoVagaService edicao, VagaService vagas, PlanoModeloRepository modelos) {
        this.edicao = edicao;
        this.vagas = vagas;
        this.modelos = modelos;
    }

    /** Escolhe (ou retira, com null) o Plano Base da vaga. */
    @Transactional
    public VagaResponse definir(Long vagaId, Long modeloId, Authentication autor) {
        Vaga v = edicao.vagaDaEmpresa(vagaId, autor, true);
        PlanoModelo novo = null;
        if (modeloId != null) {
            novo = modelos.findById(modeloId)
                    .filter(m -> m.getEmpresa().getId().equals(v.getEmpresa().getId()) && m.isAtivo()
                            && ConsistenciaPlano.completo(m))
                    .orElseThrow(() -> new RegraNegocioException(INVALIDO));
        }
        v.setPlanoModelo(novo);
        return vagas.paraResposta(v);
    }

    /** O resumo do modelo (só nas rotas da empresa: o candidato não o vê); null sem modelo. */
    public static PlanoBaseResumo resumoDe(PlanoModelo m) {
        if (m == null) {
            return null;
        }
        List<PlanoBaseResumo.Fase> fases = new ArrayList<>();
        for (PlanoModeloFase f : m.getFases()) {
            fases.add(new PlanoBaseResumo.Fase(f.getNome(), f.getFinalidade(), atividades(m, f)));
        }
        List<PlanoBaseResumo.Atividade> semFase = atividades(m, null);
        if (!semFase.isEmpty()) {
            fases.add(new PlanoBaseResumo.Fase("Geral", null, semFase));
        }
        return new PlanoBaseResumo(m.getId(), m.getObjetivoGeral(), List.copyOf(m.getObjetivosEspecificos()),
                m.getCompetencias().stream().map(Competencia::getNome).sorted(String.CASE_INSENSITIVE_ORDER).toList(), fases);
    }

    private static List<PlanoBaseResumo.Atividade> atividades(PlanoModelo m, PlanoModeloFase fase) {
        return m.getAtividades().stream().filter(a -> a.getFase() == fase)
                .map(a -> new PlanoBaseResumo.Atividade(a.getTitulo(), a.getResultadoEsperado())).toList();
    }

}
