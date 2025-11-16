// src/main/java/com/example/licoreriaApp/service/ResenaService.java
package com.example.licoreriaApp.service;

import com.example.licoreriaApp.model.Resena;
import com.example.licoreriaApp.model.Usuario;
import com.example.licoreriaApp.model.Producto;
import com.example.licoreriaApp.repository.ResenaRepository;
import com.example.licoreriaApp.repository.ProductoRepository;
import com.example.licoreriaApp.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class ResenaService {

    @Autowired
    private ResenaRepository resenaRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public List<Resena> obtenerResenasPorUsuario(Long usuarioId) {
        try {
            System.out.println("Buscando reseñas para usuario ID: " + usuarioId);
            List<Resena> resenas = resenaRepository.findByUsuarioIdOrderByFechaDesc(usuarioId);

            if (resenas == null) {
                System.out.println("El repository devolvió null para usuario: " + usuarioId);
                return new ArrayList<>();
            }

            System.out.println("Reseñas encontradas: " + resenas.size());

            // Forzar carga de relaciones dentro de la transacción
            for (Resena resena : resenas) {
                if (resena.getProducto() != null) {
                    resena.getProducto().getNombre(); // Forzar carga
                }
                if (resena.getUsuario() != null) {
                    resena.getUsuario().getNombres(); // Forzar carga
                }
            }

            return resenas;

        } catch (Exception e) {
            System.err.println("❌ Error crítico al cargar reseñas: " + e.getMessage());
            e.printStackTrace();
            return new ArrayList<>();
        }
    }

    @Transactional(readOnly = true)
    public List<Resena> obtenerResenasAprobadasPorProducto(Integer productoId) {
        try {
            return resenaRepository.findByProductoIdAndEstado(productoId, "APROBADA");
        } catch (Exception e) {
            System.err.println("Error al obtener reseñas aprobadas: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * ✅ NUEVO MÉTODO: Obtiene todas las reseñas con EAGER loading
     */
    @Transactional(readOnly = true)
    public List<Resena> obtenerTodasLasResenas() {
        try {
            List<Resena> resenas = resenaRepository.findAll();

            // Forzar carga de relaciones dentro de la transacción
            for (Resena resena : resenas) {
                if (resena.getProducto() != null) {
                    resena.getProducto().getNombre(); // Forzar carga
                }
                if (resena.getUsuario() != null) {
                    resena.getUsuario().getNombres(); // Forzar carga
                    resena.getUsuario().getApellidoPaterno(); // Forzar carga
                }
            }

            return resenas;
        } catch (Exception e) {
            System.err.println("Error al obtener todas las reseñas: " + e.getMessage());
            e.printStackTrace();
            return new ArrayList<>();
        }
    }

    @Transactional
    public Resena crearResena(Long usuarioId, Integer productoId, Integer calificacion, String comentario) {
        try {
            System.out.println("Creando reseña - Usuario: " + usuarioId + ", Producto: " + productoId);

            // Validar usuario
            Usuario usuario = usuarioRepository.findById(usuarioId)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado con ID: " + usuarioId));

            // Validar producto
            Producto producto = productoRepository.findById(productoId)
                    .orElseThrow(() -> new RuntimeException("Producto no encontrado con ID: " + productoId));

            // Verificar si ya existe reseña
            if (resenaRepository.existsByUsuarioAndProducto(usuarioId, productoId)) {
                throw new RuntimeException("Ya has reseñado este producto");
            }

            // Validar calificación
            if (calificacion < 1 || calificacion > 5) {
                throw new RuntimeException("La calificación debe estar entre 1 y 5");
            }

            // Crear y guardar reseña
            Resena nuevaResena = new Resena();
            nuevaResena.setUsuario(usuario);
            nuevaResena.setProducto(producto);
            nuevaResena.setCalificacion(calificacion);
            nuevaResena.setComentario(comentario);
            nuevaResena.setEstado("PENDIENTE");
            nuevaResena.setFecha(java.time.LocalDateTime.now());

            Resena resenaGuardada = resenaRepository.save(nuevaResena);
            System.out.println("Reseña creada exitosamente con ID: " + resenaGuardada.getId());

            return resenaGuardada;

        } catch (Exception e) {
            System.err.println("❌ Error al crear reseña: " + e.getMessage());
            throw new RuntimeException("Error al crear reseña: " + e.getMessage(), e);
        }
    }

    @Transactional
    public Resena guardarResena(Resena resena) {
        if (resena == null) {
            throw new IllegalArgumentException("La reseña no puede ser nula");
        }
        return resenaRepository.save(resena);
    }

    @Transactional(readOnly = true)
    public boolean usuarioYaResenoProducto(Long usuarioId, Integer productoId) {
        return resenaRepository.existsByUsuarioAndProducto(usuarioId, productoId);
    }

    @Transactional(readOnly = true)
    public Optional<Resena> obtenerPorId(Long id) {
        return resenaRepository.findById(id);
    }

    @Transactional
    public void eliminarResena(Long id) {
        if (!resenaRepository.existsById(id)) {
            throw new RuntimeException("Reseña no encontrada con ID: " + id);
        }
        resenaRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<Resena> obtenerResenasPendientes() {
        return resenaRepository.findByEstadoOrderByFechaDesc("PENDIENTE");
    }

    @Transactional
    public Resena aprobarResena(Long id) {
        Resena resena = resenaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Reseña no encontrada con ID: " + id));
        resena.setEstado("APROBADA");
        return resenaRepository.save(resena);
    }

    @Transactional
    public Resena rechazarResena(Long id) {
        Resena resena = resenaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Reseña no encontrada con ID: " + id));
        resena.setEstado("RECHAZADA");
        return resenaRepository.save(resena);
    }
}