package com.insutec.gestao_estagios.empresas.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.empresas.dto.EmpresaCoordResponse;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.pesquisa.Pesquisa;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A lista de empresas da coordenação (só consulta) com os números do ano letivo ativo e os cartões. Cada cartão conta
 * a mesma lista com o seu filtro, sem o filtro do próprio cartão: igual à lista por construção.
 */
@Service
public class EmpresasCoordenacaoService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");

    /** termo: nome ou NIF; estado: null = todos; comEstagiarios: só as com estágios no ano ativo. */
    public record Filtro(String termo, EstadoAprovacaoEmpresa estado, boolean comEstagiarios) {
    }

    public record Contagens(long aprovadas, long porAprovar, long comEstagiarios) {
    }

    /** Uma empresa para o filtro «Empresa» das listas: só o id e o nome. */
    public record Nome(long id, String nome) {
    }

    private final EmpresaRepository empresas;
    private final RespostasEmpresa respostas;
    private final AnoLetivoRepository anos;
    private final ContaService contaService;
    private final EntityManager em;

    public EmpresasCoordenacaoService(EmpresaRepository empresas, RespostasEmpresa respostas, AnoLetivoRepository anos,
                                      ContaService contaService, EntityManager em) {
        this.empresas = empresas;
        this.respostas = respostas;
        this.anos = anos;
        this.contaService = contaService;
        this.em = em;
    }

    @Transactional(readOnly = true)
    public Page<EmpresaCoordResponse> listar(Filtro f, Pageable pagina, Authentication autor) {
        Long i = contaService.instituicaoDoAutor(autor).getId();
        Optional<AnoLetivo> ano = anos.findByInstituicao_IdAndAtivoTrue(i);
        Page<Empresa> p = pagina(f, pagina, i, ano);
        Map<Long, Object[]> numeros = numeros(p.getContent().stream().map(Empresa::getId).toList(), i, ano);
        return p.map(e -> {
            Object[] n = numeros.get(e.getId());
            return n == null
                    ? new EmpresaCoordResponse(respostas.de(e), 0, 0, 0, null)
                    : new EmpresaCoordResponse(respostas.de(e), numero(n[1]), numero(n[2]), numero(n[3]),
                            n[4] == null ? null : Math.round(((Number) n[4]).doubleValue() * 10) / 10.0);
        });
    }

    /**
     * Todas as empresas, por nome, para o filtro «Empresa» das listas de estágios e candidaturas — também a da
     * instituição e as dos estágios externos, que aparecem nos estágios (sem limite: são só nomes).
     */
    @Transactional(readOnly = true)
    public List<Nome> nomes() {
        List<?> linhas = em.createNativeQuery("select id, nome from empresa order by lower(nome), id").getResultList();
        return linhas.stream().map(o -> {
            Object[] l = (Object[]) o;
            return new Nome(numero(l[0]), (String) l[1]);
        }).toList();
    }

    @Transactional(readOnly = true)
    public Contagens contagens(Filtro f, Authentication autor) {
        Long i = contaService.instituicaoDoAutor(autor).getId();
        Optional<AnoLetivo> ano = anos.findByInstituicao_IdAndAtivoTrue(i);
        var um = PageRequest.of(0, 1);
        return new Contagens(
                pagina(new Filtro(f.termo(), EstadoAprovacaoEmpresa.APROVADA, f.comEstagiarios()), um, i, ano).getTotalElements(),
                pagina(new Filtro(f.termo(), EstadoAprovacaoEmpresa.PENDENTE, f.comEstagiarios()), um, i, ano).getTotalElements(),
                pagina(new Filtro(f.termo(), f.estado(), true), um, i, ano).getTotalElements());
    }

    private Page<Empresa> pagina(Filtro f, Pageable pagina, Long i, Optional<AnoLetivo> ano) {
        String termo = Pesquisa.like(f.termo());
        // Sem ano ativo não há «este ano»: «com estagiários» dá uma lista vazia (e o cartão 0).
        if (f.comEstagiarios() && ano.isEmpty()) {
            return Page.empty(pagina);
        }
        boolean comEstagiarios = f.comEstagiarios();
        Instant de = ano.map(a -> a.getInicio().atStartOfDay(LUANDA).toInstant()).orElse(Instant.EPOCH);
        Instant ate = ano.map(a -> a.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant()).orElse(Instant.EPOCH);
        return empresas.daCoordenacao(termo, f.estado(), comEstagiarios, i, de, ate, true, pagina);
    }

    /** Por empresa: id, estágios do ano, a decorrer, concluídos e a média das notas fechadas. */
    private Map<Long, Object[]> numeros(List<Long> ids, Long i, Optional<AnoLetivo> ano) {
        Map<Long, Object[]> r = new HashMap<>();
        if (ids.isEmpty() || ano.isEmpty()) {
            return r;
        }
        List<?> linhas = em.createNativeQuery("""
                select s.empresa_id, count(*),
                       count(*) filter (where s.estado in ('EM_PREPARACAO', 'EM_CURSO')),
                       count(*) filter (where s.estado = 'CONCLUIDO'),
                       avg(a.nota_final)
                from estagio s join estudante e on e.usuario_id = s.estudante_id
                left join avaliacao a on a.estagio_id = s.id and a.estado = 'FECHADA'
                where e.instituicao_id = :i and s.empresa_id in (:ids)
                  and ((s.criado_em >= :de and s.criado_em < :ate) or s.estado in ('EM_PREPARACAO', 'EM_CURSO'))
                group by s.empresa_id""")
                .setParameter("i", i).setParameter("ids", ids)
                .setParameter("de", java.sql.Timestamp.from(ano.get().getInicio().atStartOfDay(LUANDA).toInstant()))
                .setParameter("ate", java.sql.Timestamp.from(ano.get().getFim().plusDays(1).atStartOfDay(LUANDA).toInstant()))
                .getResultList();
        for (Object o : linhas) {
            Object[] l = (Object[]) o;
            r.put(numero(l[0]), l);
        }
        return r;
    }

    private static long numero(Object o) {
        return ((Number) o).longValue();
    }
}
