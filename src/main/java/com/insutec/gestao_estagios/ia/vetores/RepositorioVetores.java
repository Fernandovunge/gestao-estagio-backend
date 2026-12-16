package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.ia.IaProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Acesso à tabela vetor_ia. A coluna "vetor" (pgvector) não tem mapeamento JPA:
 * é escrita como texto "[a,b,…]" convertido com ::vector.
 */
@Repository
public class RepositorioVetores {

    /** Regra de "vaga aberta" da Fase 2, em SQL (alias v = vaga, e = empresa). */
    private static final String VAGA_ABERTA = """
            v.estado = 'PUBLICADA' AND e.conta_ativa AND e.estado_aprovacao = 'APROVADA'
            AND v.data_limite_candidatura >= :hoje
            AND v.numero_vagas > (SELECT count(*) FROM candidatura o WHERE o.vaga_id = v.id AND o.estado IN ('APROVADA', 'CONFIRMADA'))
            AND NOT EXISTS (SELECT 1 FROM candidatura c WHERE c.vaga_id = v.id AND c.estudante_id = :estudante)
            """;

    /**
     * Vetor que serve para comparar (%1$s = alias): do modelo atual, calculado ou à espera do novo. Enquanto o perfil
     * é recalculado, o vetor anterior continua a servir, em vez de a compatibilidade e as recomendações desaparecerem.
     */
    private static final String UTIL = "%1$s.vetor IS NOT NULL AND %1$s.estado IN ('ATUALIZADO', 'PENDENTE') AND %1$s.modelo = ?";
    private static final String UTIL_NOMEADO =
            "%1$s.vetor IS NOT NULL AND %1$s.estado IN ('ATUALIZADO', 'PENDENTE') AND %1$s.modelo = :modelo";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate nomeado;
    private final IaProperties propriedades;

    public RepositorioVetores(JdbcTemplate jdbc, IaProperties propriedades) {
        this.jdbc = jdbc;
        this.nomeado = new NamedParameterJdbcTemplate(jdbc);
        this.propriedades = propriedades;
    }

    public void marcarPendente(TipoVetor tipo, long id) {
        jdbc.update("""
                INSERT INTO vetor_ia (tipo, entidade_id, estado, tentativas, atualizado_em)
                VALUES (?, ?, 'PENDENTE', 0, now())
                ON CONFLICT (tipo, entidade_id) DO UPDATE
                SET estado = 'PENDENTE', tentativas = 0, proxima_tentativa_em = NULL, atualizado_em = now()
                """, tipo.name(), id);
    }

    /** Vetores calculados com outro modelo não se comparam com os atuais: voltam a pendentes. */
    public int marcarOutrosModelosPendentes(String modelo) {
        return jdbc.update("""
                UPDATE vetor_ia SET estado = 'PENDENTE', tentativas = 0, proxima_tentativa_em = NULL,
                    atualizado_em = now()
                WHERE estado = 'ATUALIZADO' AND modelo IS DISTINCT FROM ?
                """, modelo);
    }

    /** Marca tudo para recalcular (ex.: depois de trocar de modelo). */
    public int marcarTodosPendentes() {
        return jdbc.update("""
                INSERT INTO vetor_ia (tipo, entidade_id, estado, tentativas, atualizado_em)
                SELECT t.tipo, t.id, 'PENDENTE', 0, now() FROM (
                    SELECT 'ESTUDANTE' AS tipo, usuario_id AS id FROM estudante
                    UNION ALL SELECT 'VAGA', id FROM vaga
                    UNION ALL SELECT 'VAGA_AREA', id FROM vaga
                    UNION ALL SELECT 'CURSO', id FROM curso
                ) t
                ON CONFLICT (tipo, entidade_id) DO UPDATE
                SET estado = 'PENDENTE', tentativas = 0, proxima_tentativa_em = NULL, atualizado_em = now()
                """);
    }

    /**
     * Reserva (bloqueia) pendentes prontos a tratar. Tem de correr dentro de uma transação. O perfil do estudante passa
     * à frente: quem o alterou está à espera do resultado; vagas e cursos podem esperar pela volta seguinte.
     */
    public List<LinhaVetor> reservarPendentes(int limite) {
        return jdbc.query("""
                SELECT tipo, entidade_id, estado, modelo, hash_texto, tentativas, vetor IS NOT NULL AS tem_vetor
                FROM vetor_ia
                WHERE estado = 'PENDENTE' AND (proxima_tentativa_em IS NULL OR proxima_tentativa_em <= now())
                ORDER BY CASE WHEN tipo IN ('ESTUDANTE', 'INTERESSES') THEN 0 ELSE 1 END, atualizado_em
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, (rs, i) -> new LinhaVetor(
                TipoVetor.valueOf(rs.getString("tipo")),
                rs.getLong("entidade_id"),
                EstadoVetor.valueOf(rs.getString("estado")),
                rs.getString("modelo"),
                rs.getString("hash_texto"),
                rs.getInt("tentativas"),
                rs.getBoolean("tem_vetor")), limite);
    }

    public void gravarVetor(TipoVetor tipo, long id, float[] vetor, String modelo, String hash) {
        jdbc.update("""
                UPDATE vetor_ia SET vetor = ?::vector, modelo = ?, hash_texto = ?, estado = 'ATUALIZADO',
                    tentativas = 0, proxima_tentativa_em = NULL, ultimo_erro = NULL, atualizado_em = now()
                WHERE tipo = ? AND entidade_id = ?
                """, texto(vetor), modelo, hash, tipo.name(), id);
    }

    public void marcarAtualizado(TipoVetor tipo, long id) {
        jdbc.update("""
                UPDATE vetor_ia SET estado = 'ATUALIZADO', tentativas = 0, proxima_tentativa_em = NULL,
                    ultimo_erro = NULL, atualizado_em = now()
                WHERE tipo = ? AND entidade_id = ?
                """, tipo.name(), id);
    }

    public void marcarSemTexto(TipoVetor tipo, long id, String hash) {
        jdbc.update("""
                UPDATE vetor_ia SET vetor = NULL, modelo = NULL, hash_texto = ?, estado = 'SEM_TEXTO',
                    tentativas = 0, proxima_tentativa_em = NULL, ultimo_erro = NULL, atualizado_em = now()
                WHERE tipo = ? AND entidade_id = ?
                """, hash, tipo.name(), id);
    }

    public void registarFalha(TipoVetor tipo, long id, int tentativas, Instant proxima, EstadoVetor estado,
                              String erro) {
        jdbc.update("""
                UPDATE vetor_ia SET tentativas = ?, proxima_tentativa_em = ?, estado = ?, ultimo_erro = ?,
                    atualizado_em = now()
                WHERE tipo = ? AND entidade_id = ?
                """, tentativas, proxima == null ? null : Timestamp.from(proxima), estado.name(), erro,
                tipo.name(), id);
    }

    public void apagar(TipoVetor tipo, long id) {
        jdbc.update("DELETE FROM vetor_ia WHERE tipo = ? AND entidade_id = ?", tipo.name(), id);
    }

    public Optional<EstadoVetor> estado(TipoVetor tipo, long id) {
        // Um vetor de outro modelo ainda não serve: conta como pendente.
        return jdbc.query("""
                        SELECT CASE WHEN estado = 'ATUALIZADO' AND modelo IS DISTINCT FROM ? THEN 'PENDENTE'
                                    ELSE estado END
                        FROM vetor_ia WHERE tipo = ? AND entidade_id = ?
                        """,
                        (rs, i) -> EstadoVetor.valueOf(rs.getString(1)), propriedades.getModelo(), tipo.name(), id)
                .stream().findFirst();
    }

    /** Há um vetor do modelo atual que serve para comparar, mesmo que o novo esteja a ser calculado. */
    public boolean temVetorDoModelo(TipoVetor tipo, long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM vetor_ia t WHERE t.tipo = ? AND t.entidade_id = ? AND " + UTIL.formatted("t") + ")",
                Boolean.class, tipo.name(), id, propriedades.getModelo()));
    }

    /** O perfil do estudante (resumo, CV ou interesses) mudou há pouco e o vetor novo ainda não está pronto. */
    public boolean perfilPorAtualizar(long estudanteId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM vetor_ia WHERE tipo IN ('ESTUDANTE', 'INTERESSES') AND entidade_id = ?
                               AND estado = 'PENDENTE' AND atualizado_em > now() - interval '2 minutes')
                """, Boolean.class, estudanteId));
    }

    public Map<EstadoVetor, Long> contagens() {
        Map<EstadoVetor, Long> resultado = new EnumMap<>(EstadoVetor.class);
        jdbc.query("SELECT estado, count(*) FROM vetor_ia GROUP BY estado",
                rs -> {
                    resultado.put(EstadoVetor.valueOf(rs.getString(1)), rs.getLong(2));
                });
        return resultado;
    }

    /** Cosseno entre dois vetores do modelo atual (ver UTIL: o anterior conta enquanto o novo é calculado). */
    public OptionalDouble semelhanca(TipoVetor tipoA, long idA, TipoVetor tipoB, long idB) {
        List<Double> r = jdbc.query("""
                SELECT 1 - (a.vetor <=> b.vetor)
                FROM vetor_ia a, vetor_ia b
                WHERE a.tipo = ? AND a.entidade_id = ? AND %s
                  AND b.tipo = ? AND b.entidade_id = ? AND %s
                """.formatted(UTIL.formatted("a"), UTIL.formatted("b")),
                (rs, i) -> rs.getDouble(1), tipoA.name(), idA, propriedades.getModelo(),
                tipoB.name(), idB, propriedades.getModelo());
        return r.isEmpty() ? OptionalDouble.empty() : OptionalDouble.of(r.getFirst());
    }

    /** Cosseno estudante↔vaga para várias vagas de uma vez (os mesmos vetores que em semelhanca). */
    public Map<Long, Double> semelhancasEstudanteVagas(long estudanteId, Collection<Long> vagaIds) {
        Map<Long, Double> resultado = new HashMap<>();
        if (vagaIds.isEmpty()) {
            return resultado;
        }
        nomeado.query("""
                SELECT v.entidade_id, 1 - (v.vetor <=> e.vetor)
                FROM vetor_ia v, vetor_ia e
                WHERE e.tipo = 'ESTUDANTE' AND e.entidade_id = :estudante AND %s
                  AND v.tipo = 'VAGA' AND v.entidade_id IN (:vagas) AND %s
                """.formatted(UTIL_NOMEADO.formatted("e"), UTIL_NOMEADO.formatted("v")),
                new MapSqlParameterSource("estudante", estudanteId).addValue("vagas", vagaIds)
                        .addValue("modelo", propriedades.getModelo()),
                rs -> {
                    resultado.put(rs.getLong(1), rs.getDouble(2));
                });
        return resultado;
    }

    /** Vagas abertas, ainda sem candidatura do estudante, mais próximas do vetor dele. */
    public List<Long> vagasAbertasMaisProximas(long estudanteId, LocalDate hoje, int limite) {
        return nomeado.queryForList("""
                SELECT v.id
                FROM vaga v
                JOIN empresa e ON e.id = v.empresa_id
                JOIN vetor_ia vv ON vv.tipo = 'VAGA' AND vv.entidade_id = v.id AND vv.estado = 'ATUALIZADO'
                    AND vv.modelo = :modelo
                JOIN vetor_ia ve ON ve.tipo = 'ESTUDANTE' AND ve.entidade_id = :estudante AND %s
                WHERE %s
                ORDER BY vv.vetor <=> ve.vetor
                LIMIT :limite
                """.formatted(UTIL_NOMEADO.formatted("ve"), VAGA_ABERTA), parametros(estudanteId, hoje, limite), Long.class);
    }

    /** Vagas abertas, ainda sem candidatura do estudante, das mais recentes para as mais antigas. */
    public List<Long> vagasAbertasRecentes(long estudanteId, LocalDate hoje, int limite) {
        return nomeado.queryForList("""
                SELECT v.id
                FROM vaga v
                JOIN empresa e ON e.id = v.empresa_id
                WHERE %s
                ORDER BY v.data_publicacao DESC NULLS LAST, v.id DESC
                LIMIT :limite
                """.formatted(VAGA_ABERTA), parametros(estudanteId, hoje, limite), Long.class);
    }

    private MapSqlParameterSource parametros(long estudanteId, LocalDate hoje, int limite) {
        return new MapSqlParameterSource("estudante", estudanteId)
                .addValue("hoje", hoje)
                .addValue("limite", limite)
                .addValue("modelo", propriedades.getModelo());
    }

    static String texto(float[] vetor) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < vetor.length; i++) {
            if (i > 0) {
                s.append(',');
            }
            s.append(vetor[i]);
        }
        return s.append(']').toString();
    }
}
