// src/main/java/com/example/licoreriaApp/controller/ResenaController.java
package com.example.licoreriaApp.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import com.example.licoreriaApp.model.Resena;
import com.example.licoreriaApp.model.Usuario;
import com.example.licoreriaApp.service.ResenaService;
import jakarta.servlet.http.HttpSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class ResenaController {

    @Autowired
    private ResenaService resenaService;

    // ========== PÁGINAS HTML ==========
    @GetMapping("/mis-resenas")
    public String mostrarMisResenas(HttpSession session, Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuario");
        if (usuario == null) {
            model.addAttribute("error", "Debe iniciar sesión para ver sus reseñas");
            model.addAttribute("resenas", new ArrayList<>());
            return "mis-resenas";
        }

        try {
            List<Resena> resenas = resenaService.obtenerResenasPorUsuario(usuario.getId());

            if (resenas == null) {
                resenas = new ArrayList<>();
            }

            // Debug mejorado
            System.out.println("=== DEBUG RESEÑAS ===");
            System.out.println("Usuario ID: " + usuario.getId());
            System.out.println("Total reseñas: " + resenas.size());

            model.addAttribute("resenas", resenas);

        } catch (Exception e) {
            System.err.println("Error en mis-resenas: " + e.getMessage());
            e.printStackTrace();
            model.addAttribute("errorMessage", "Error al cargar las reseñas: " + e.getMessage());
            model.addAttribute("resenas", new ArrayList<>());
        }

        return "mis-resenas";
    }

    // ========== ENDPOINTS API ==========
    @GetMapping("/api/resenas/producto/{productoId}")
    @ResponseBody
    public ResponseEntity<List<Resena>> obtenerResenasPorProducto(@PathVariable Integer productoId) {
        try {
            List<Resena> resenas = resenaService.obtenerResenasAprobadasPorProducto(productoId);
            return ResponseEntity.ok(resenas);
        } catch (Exception e) {
            System.err.println("Error al obtener reseñas: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/resenas/producto/{productoId}/stats")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> obtenerEstadisticasResenas(@PathVariable Integer productoId) {
        try {
            List<Resena> resenas = resenaService.obtenerResenasAprobadasPorProducto(productoId);
            Map<String, Object> stats = new HashMap<>();

            if (resenas.isEmpty()) {
                stats.put("total", 0);
                stats.put("promedio", 0.0);
            } else {
                double promedio = resenas.stream()
                        .mapToInt(Resena::getCalificacion)
                        .average()
                        .orElse(0.0);
                stats.put("total", resenas.size());
                stats.put("promedio", Math.round(promedio * 10.0) / 10.0);
            }

            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/api/resenas")
    @ResponseBody
    public ResponseEntity<?> crearResena(@RequestBody Map<String, Object> resenaData, HttpSession session) {
        try {
            Usuario usuario = (Usuario) session.getAttribute("usuario");
            if (usuario == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Debe iniciar sesión");
            }

            Integer productoId = (Integer) resenaData.get("productoId");
            Integer calificacion = (Integer) resenaData.get("calificacion");
            String comentario = (String) resenaData.get("comentario");

            // Validaciones
            if (productoId == null || calificacion == null || comentario == null) {
                return ResponseEntity.badRequest().body("Datos incompletos");
            }
            if (calificacion < 1 || calificacion > 5) {
                return ResponseEntity.badRequest().body("Calificación debe ser entre 1 y 5");
            }
            if (comentario.trim().length() < 10) {
                return ResponseEntity.badRequest().body("El comentario debe tener al menos 10 caracteres");
            }

            // Crear reseña
            Resena nuevaResena = resenaService.crearResena(
                    usuario.getId(),
                    productoId,
                    calificacion,
                    comentario.trim());

            Map<String, Object> response = new HashMap<>();
            response.put("id", nuevaResena.getId());
            response.put("mensaje", "Reseña creada exitosamente - En proceso de moderación");
            response.put("estado", nuevaResena.getEstado());
            response.put("fecha", nuevaResena.getFecha());

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error al crear reseña: " + e.getMessage());
        }
    }

    @DeleteMapping("/api/resenas/{id}")
    @ResponseBody
    public ResponseEntity<?> eliminarResena(@PathVariable Long id, HttpSession session) {
        try {
            Usuario usuario = (Usuario) session.getAttribute("usuario");
            if (usuario == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Debe iniciar sesión");
            }

            // Verificar que la reseña pertenece al usuario
            Resena resena = resenaService.obtenerPorId(id)
                    .orElseThrow(() -> new RuntimeException("Reseña no encontrada"));

            if (!resena.getUsuario().getId().equals(usuario.getId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No tiene permisos para eliminar esta reseña");
            }

            resenaService.eliminarResena(id);
            return ResponseEntity.ok().body("Reseña eliminada exitosamente");

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error al eliminar reseña: " + e.getMessage());
        }
    }
}