package com.insutec.gestao_estagios.externos.service;

import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.empresas.service.Nif;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.Locale;
import java.util.regex.Pattern;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.PreparacaoEstagio;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoResponse;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.util.List;
import java.util.Set;

/** O estudante regista um estágio numa empresa fora do sistema (spec 2026-11-01, Parte 2). */
@Service
public class PedidoExternoService {

    static final String PASTA = "externos";

    private final PedidoEstagioExternoRepository repositorio;
    private final EstudanteAtual estudanteAtual;
    private final EstagioRepository estagioRepository;
    private final ArmazenamentoFicheiros armazenamento;
    private final PreparacaoEstagio preparacao;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public PedidoExternoService(PedidoEstagioExternoRepository repositorio, EstudanteAtual estudanteAtual,
                                EstagioRepository estagioRepository, ArmazenamentoFicheiros armazenamento,
                                PreparacaoEstagio preparacao, Clock relogio, ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.repositorio = repositorio;
        this.estudanteAtual = estudanteAtual;
        this.estagioRepository = estagioRepository;
        this.armazenamento = armazenamento;
        this.preparacao = preparacao;
        this.relogio = relogio;
    }

    @Transactional
    public PedidoExternoResponse criar(PedidoExternoRequest r, MultipartFile comprovativo, Authentication autor) {
        Estudante estudante = estudanteAtual.obter(autor);
        if (estagioRepository.existsByEstudante_IdAndEstadoNot(estudante.getId(), EstadoEstagio.INTERROMPIDO)) {
            throw new RegraNegocioException("Já tem um estágio.");
        }
        if (repositorio.existsByEstudante_IdAndEstadoIn(estudante.getId(), Set.of(EstadoPedidoExterno.PENDENTE))) {
            throw new RegraNegocioException("Já tem um pedido por decidir.");
        }
        String nif = Nif.de(r.empresaNif());
        PreparacaoEstagio.Horario h = preparacao.validar(r.horario());

        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setEstudante(estudante);
        p.setEmpresaNome(r.empresaNome().trim());
        p.setEmpresaNif(nif);
        p.setEmpresaContacto(contacto(r.empresaContacto()));
        p.setEmpresaLocalidade(vazioANulo(r.empresaLocalidade()));
        p.setEmpresaSetor(vazioANulo(r.empresaSetor()));
        p.setEmpresaTipo(vazioANulo(r.empresaTipo()));
        p.setResponsavelNome(vazioANulo(r.responsavelNome()));
        p.setResponsavelCargo(vazioANulo(r.responsavelCargo()));
        p.setDataInicio(h.inicio());
        p.setDataFim(h.fim());
        p.setModalidade(h.modalidade());
        p.setDiasTrabalho(h.dias());
        p.setDiasPresenciais(h.presenciais());
        p.setHoraEntrada(h.entrada());
        p.setHoraSaida(h.saida());
        p.setPausaMinutos(h.pausa());
        p.setLocal(h.local());
        p.setEstado(EstadoPedidoExterno.PENDENTE);
        p.setComprovativo(armazenamento.guardarPdf(comprovativo, PASTA, estudante.getUsuario()));
        try {
            // O índice único dos pendentes apanha dois pedidos ao mesmo tempo (o exists acima não chega).
            PedidoEstagioExterno gravado = repositorio.saveAndFlush(p);
            eventos.publishEvent(new PedidoExternoMudou(gravado.getId(), estudante.getUsuario().getId()));
            return PedidoExternoResponse.de(gravado);
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException("Já tem um pedido por decidir.");
        }
    }

    @Transactional(readOnly = true)
    public List<PedidoExternoResponse> meus(Authentication autor) {
        return repositorio.findByEstudante_IdOrderByCriadoEmDesc(estudanteAtual.obter(autor).getId()).stream()
                .map(PedidoExternoResponse::de).toList();
    }

    @Transactional
    public PedidoExternoResponse cancelar(Long id, Authentication autor) {
        PedidoEstagioExterno p = meu(id, autor);
        if (p.getEstado() != EstadoPedidoExterno.PENDENTE) {
            throw new RegraNegocioException("Só pode cancelar um pedido por decidir.");
        }
        p.setEstado(EstadoPedidoExterno.CANCELADO);
        p.setDecididoEm(relogio.instant());
        return PedidoExternoResponse.de(repositorio.save(p));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> meuComprovativo(Long id, Authentication autor) {
        Long estudanteId = estudanteAtual.obter(autor).getId();
        PedidoEstagioExterno p = repositorio.findById(id)
                .filter(x -> x.getEstudante().getId().equals(estudanteId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
        return RespostaFicheiro.pdf(p.getComprovativo(),
                armazenamento.ler(p.getComprovativo()));
    }

    private PedidoEstagioExterno meu(Long id, Authentication autor) {
        Long estudanteId = estudanteAtual.obter(autor).getId();
        return repositorio.findByIdParaAtualizar(id)
                .filter(p -> p.getEstudante().getId().equals(estudanteId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern TELEFONE = Pattern.compile("^\\+?[0-9 ()-]{6,30}$");

    /** Email (em minúsculas) ou telefone até 30 caracteres: vai para a ficha da empresa externa. */
    static String contacto(String c) {
        String t = c.trim();
        if (EMAIL.matcher(t).matches() && t.length() <= 254) {
            return t.toLowerCase(Locale.ROOT);
        }
        if (TELEFONE.matcher(t).matches()) {
            return t;
        }
        throw new RegraNegocioException("Indique um email ou um telefone (até 30 caracteres) da empresa.");
    }

    private static String vazioANulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
