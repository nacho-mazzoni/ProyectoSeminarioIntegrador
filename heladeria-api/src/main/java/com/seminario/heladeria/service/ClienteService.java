package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.ClienteRequest;
import com.seminario.heladeria.entity.Cliente;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;

    public ClienteService(ClienteRepository clienteRepository,
                          UsuarioRepository usuarioRepository) {
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public Cliente findById(Long id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
    }

    @Transactional
    public Cliente crearOCargar(Usuario usuario, String telefono) {
        return clienteRepository.findByIdUsuario(usuario.getIdUsuario())
                .orElseGet(() -> {
                    Cliente cliente = new Cliente();
                    cliente.setUsuario(usuario);
                    asignarTelefono(cliente, telefono);
                    return clienteRepository.save(cliente);
                });
    }

    @Transactional
    public Cliente actualizar(Long idUsuario, String telefono) {
        ClienteRequest request = new ClienteRequest();
        request.setTelefono(telefono);
        return actualizar(idUsuario, request);
    }

    /**
     * Updates the contact data and the alert preferences. The phone is also the WhatsApp number:
     * it is normalized to E.164 and rejected when it cannot be read. Automatic WhatsApp needs a
     * number and an explicit consent (its date is kept).
     */
    @Transactional
    public Cliente actualizar(Long idUsuario, ClienteRequest request) {
        Cliente cliente = clienteRepository.findByIdUsuario(idUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
        asignarTelefono(cliente, request.getTelefono());
        if (request.getAceptaAvisosEmail() != null) {
            cliente.setAceptaAvisosEmail(request.getAceptaAvisosEmail());
        }
        boolean aceptaWhatsapp = request.getAceptaWhatsapp() != null
                ? request.getAceptaWhatsapp() : cliente.isAceptaWhatsapp();
        if (aceptaWhatsapp && cliente.getTelefonoWhatsapp() == null) {
            if (Boolean.TRUE.equals(request.getAceptaWhatsapp())) {
                throw new BusinessRuleException("Cargá tu WhatsApp para recibir avisos por ese medio");
            }
            aceptaWhatsapp = false; // the number was removed: the consent goes with it
        }
        if (aceptaWhatsapp != cliente.isAceptaWhatsapp()) {
            cliente.setAceptaWhatsapp(aceptaWhatsapp);
            cliente.setAceptaWhatsappEn(aceptaWhatsapp ? Instant.now() : null);
        }
        return clienteRepository.save(cliente);
    }

    /** Sets the phone as typed and its WhatsApp form; an unreadable number is a business error. */
    public static void asignarTelefono(Cliente cliente, String telefono) {
        String limpio = telefono == null || telefono.isBlank() ? null : telefono.trim();
        try {
            cliente.setTelefonoWhatsapp(TelefonoWhatsapp.normalizar(limpio));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(e.getMessage());
        }
        cliente.setTelefono(limpio);
    }
}
