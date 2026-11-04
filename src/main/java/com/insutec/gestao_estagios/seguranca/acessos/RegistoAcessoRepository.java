package com.insutec.gestao_estagios.seguranca.acessos;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface RegistoAcessoRepository extends JpaRepository<RegistoAcesso, Long> {

    @Modifying
    @Query("delete from RegistoAcesso r where r.criadoEm < :limite")
    int apagarAnteriores(@Param("limite") Instant limite);

    /**
     * Pesquisa para o ADMIN. usuarioId e evento null = sem filtro;
     * identificador e ip vazios = sem filtro. O identificador procura texto
     * contido, sem distinguir maiúsculas; o ip tem de ser igual.
     */
    @Query(value = """
            select new com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessoResponse(
                r.id, r.usuarioId, u.nomeCompleto, r.identificador, r.evento, r.ip, r.userAgent, r.criadoEm)
            from RegistoAcesso r left join Usuario u on u.id = r.usuarioId
            where (:usuarioId is null or r.usuarioId = :usuarioId)
              and (:identificador = '' or lower(r.identificador) like lower(concat('%', :identificador, '%')))
              and (:evento is null or r.evento = :evento)
              and (:ip = '' or r.ip = :ip)
              and r.criadoEm >= :desde and r.criadoEm <= :ate
            """,
            countQuery = """
            select count(r) from RegistoAcesso r
            where (:usuarioId is null or r.usuarioId = :usuarioId)
              and (:identificador = '' or lower(r.identificador) like lower(concat('%', :identificador, '%')))
              and (:evento is null or r.evento = :evento)
              and (:ip = '' or r.ip = :ip)
              and r.criadoEm >= :desde and r.criadoEm <= :ate
            """)
    Page<RegistoAcessoResponse> pesquisar(@Param("usuarioId") Long usuarioId,
                                          @Param("identificador") String identificador,
                                          @Param("evento") EventoAcesso evento,
                                          @Param("ip") String ip,
                                          @Param("desde") Instant desde,
                                          @Param("ate") Instant ate,
                                          Pageable pageable);

    /** Último login certo de cada conta dada: {usuarioId, criadoEm}. */
    @Query("""
            select r.usuarioId, max(r.criadoEm) from RegistoAcesso r
            where r.usuarioId in :ids and r.evento = com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso.LOGIN_SUCESSO
            group by r.usuarioId
            """)
    List<Object[]> ultimosLogins(@Param("ids") java.util.Collection<Long> ids);
}
