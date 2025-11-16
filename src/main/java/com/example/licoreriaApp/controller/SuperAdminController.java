// licoreriaApp/src/main/java/com/example/licoreriaApp/controller/SuperAdminController.java
package com.example.licoreriaApp.controller;

import com.example.licoreriaApp.model.*;
import com.example.licoreriaApp.service.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpSession;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/superAdmin")
public class SuperAdminController {

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private CompraService compraService;

    // Rutas donde se guardarán las imágenes
    private static final String UPLOAD_DIR_PRODUCTOS = "src/main/resources/static/img/productos/";
    private static final String UPLOAD_DIR_CATEGORIAS = "src/main/resources/static/img/categorias/";

    // =========================================
    // 🔷 MIDDLEWARE DE PERMISOS
    // =========================================
    private boolean tienePermiso(HttpSession session, String rolRequerido) {
        Usuario usuario = (Usuario) session.getAttribute("usuario");
        if (usuario == null)
            return false;

        switch (rolRequerido) {
            case "ROLE_SUPER_ADMIN":
                return usuario.esSuperAdmin();
            case "ROLE_ADMIN":
                return usuario.esAdmin() || usuario.esSuperAdmin();
            default:
                return usuario.tieneRol(rolRequerido);
        }
    }

    // =========================================
    // 🔷 DASHBOARD Y PÁGINAS PRINCIPALES
    // =========================================
    @GetMapping("")
    public String homeSuperAdmin(HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }
        return "redirect:/superAdmin/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);

        // Estadísticas reales
        try {
            model.addAttribute("totalProductos", productoService.contarTotal());
            model.addAttribute("productosDisponibles", productoService.contarDisponibles());
            model.addAttribute("stockTotal", productoService.calcularValorStockTotal());
            model.addAttribute("totalCategorias", categoriaService.listarTodas().size());
        } catch (Exception e) {
            model.addAttribute("totalProductos", 0);
            model.addAttribute("productosDisponibles", 0);
            model.addAttribute("stockTotal", 0.0);
            model.addAttribute("totalCategorias", 0);
        }

        return "superAdmin/dashboard";
    }

    @GetMapping("/acceso-denegado")
    public String accesoDenegado(HttpSession session, Model model) {
        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);
        return "acceso-denegado";
    }

    // EN SuperAdminController.java - AGREGAR estos métodos:

    /**
     * Verifica si el usuario tiene un permiso específico
     */
    private boolean tienePermisoEspecifico(HttpSession session, String codigoPermiso) {
        Usuario usuario = (Usuario) session.getAttribute("usuario");
        if (usuario == null)
            return false;

        // Super Admin tiene todos los permisos
        if (usuario.esSuperAdmin()) {
            return true;
        }

        return usuario.getRoles().stream()
                .anyMatch(rol -> rol.tienePermiso(codigoPermiso));
    }

    /**
     * Verifica permisos y redirige si no tiene acceso
     */
    private String verificarPermiso(HttpSession session, String codigoPermiso, String redirectUrl) {
        if (!tienePermisoEspecifico(session, codigoPermiso)) {
            return "redirect:/acceso-denegado";
        }
        return null;
    }
    // =========================================
    // 🔷 GESTIÓN DE PRODUCTOS
    // =========================================

    @GetMapping("/productos")
    public String gestionProductos(HttpSession session, Model model) {
        // Verificar permiso específico
        String redireccion = verificarPermiso(session, "PRODUCTO_VER", "/acceso-denegado");
        if (redireccion != null)
            return redireccion;

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("categorias", categoriaService.listarTodas());

        return "superAdmin/gestion-productos";
    }

    @GetMapping("/productos/{id}")
    @ResponseBody
    public ResponseEntity<Producto> obtenerProducto(@PathVariable int id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        Producto producto = productoService.obtenerPorId(id);
        if (producto == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(producto);
    }

    @PostMapping("/productos/agregar")
    public String agregarProducto(
            @RequestParam("nombre") String nombre,
            @RequestParam("categoriaId") int categoriaId,
            @RequestParam("precio") double precio,
            @RequestParam("stock") int stock,
            @RequestParam(value = "descripcion", required = false) String descripcion,
            @RequestParam(value = "imagenFile", required = false) MultipartFile imagenFile,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        // Verificar permiso específico para crear
        if (!tienePermisoEspecifico(session, "PRODUCTO_CREAR")) {
            redirectAttributes.addFlashAttribute("error", "No tienes permiso para crear productos");
            return "redirect:/superAdmin/productos";
        }

        try {
            // Validaciones
            if (nombre == null || nombre.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El nombre del producto es obligatorio");
                return "redirect:/superAdmin/productos";
            }

            if (precio < 0) {
                redirectAttributes.addFlashAttribute("error", "El precio no puede ser negativo");
                return "redirect:/superAdmin/productos";
            }

            if (stock < 0) {
                redirectAttributes.addFlashAttribute("error", "El stock no puede ser negativo");
                return "redirect:/superAdmin/productos";
            }

            // Buscar categoría
            Categoria categoria = categoriaService.obtenerPorId(categoriaId);
            if (categoria == null) {
                redirectAttributes.addFlashAttribute("error", "Categoría no válida");
                return "redirect:/superAdmin/productos";
            }

            // Crear el producto
            Producto producto = new Producto();
            producto.setNombre(nombre.trim());
            producto.setCategoria(categoria);
            producto.setPrecio(precio);
            producto.setStock(stock);
            producto.setDescripcion(descripcion != null ? descripcion.trim() : "");
            producto.setDisponible(stock > 0);

            // Procesar imagen si se subió
            if (imagenFile != null && !imagenFile.isEmpty()) {
                String rutaImagen = guardarImagen(imagenFile, UPLOAD_DIR_PRODUCTOS, "/img/productos/");
                producto.setImagen(rutaImagen);
            }

            // Guardar en la base de datos
            productoService.guardar(producto);

            redirectAttributes.addFlashAttribute("success",
                    "Producto '" + nombre + "' agregado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al agregar el producto: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/productos";
    }

    @PostMapping("/productos/editar")
    public String editarProducto(
            @RequestParam("id") int id,
            @RequestParam("nombre") String nombre,
            @RequestParam("categoriaId") int categoriaId,
            @RequestParam("precio") double precio,
            @RequestParam("stock") int stock,
            @RequestParam(value = "descripcion", required = false) String descripcion,
            @RequestParam(value = "imagenFile", required = false) MultipartFile imagenFile,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        // Verificar permiso específico para editar
        if (!tienePermisoEspecifico(session, "PRODUCTO_EDITAR")) {
            redirectAttributes.addFlashAttribute("error", "No tienes permiso para editar productos");
            return "redirect:/superAdmin/productos";
        }

        try {
            // Obtener producto existente
            Producto producto = productoService.obtenerPorId(id);
            if (producto == null) {
                redirectAttributes.addFlashAttribute("error", "Producto no encontrado");
                return "redirect:/superAdmin/productos";
            }

            // Validaciones
            if (nombre == null || nombre.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El nombre del producto es obligatorio");
                return "redirect:/superAdmin/productos";
            }

            if (precio < 0) {
                redirectAttributes.addFlashAttribute("error", "El precio no puede ser negativo");
                return "redirect:/superAdmin/productos";
            }

            if (stock < 0) {
                redirectAttributes.addFlashAttribute("error", "El stock no puede ser negativo");
                return "redirect:/superAdmin/productos";
            }

            // Buscar categoría
            Categoria categoria = categoriaService.obtenerPorId(categoriaId);
            if (categoria == null) {
                redirectAttributes.addFlashAttribute("error", "Categoría no válida");
                return "redirect:/superAdmin/productos";
            }

            // Actualizar datos del producto
            producto.setNombre(nombre.trim());
            producto.setCategoria(categoria);
            producto.setPrecio(precio);
            producto.setStock(stock);
            producto.setDescripcion(descripcion != null ? descripcion.trim() : "");
            producto.setDisponible(stock > 0);

            // Procesar nueva imagen si se subió
            if (imagenFile != null && !imagenFile.isEmpty()) {
                // Eliminar imagen anterior si existe
                if (producto.getImagen() != null && !producto.getImagen().isEmpty()) {
                    eliminarImagen(producto.getImagen(), UPLOAD_DIR_PRODUCTOS);
                }
                String rutaImagen = guardarImagen(imagenFile, UPLOAD_DIR_PRODUCTOS, "/img/productos/");
                producto.setImagen(rutaImagen);
            }

            // Guardar cambios
            productoService.guardar(producto);

            redirectAttributes.addFlashAttribute("success",
                    "Producto '" + nombre + "' actualizado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al actualizar el producto: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/productos";
    }

    @GetMapping("/productos/eliminar/{id}")
    public String eliminarProducto(
            @PathVariable int id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Producto producto = productoService.obtenerPorId(id);
            if (producto == null) {
                redirectAttributes.addFlashAttribute("error", "Producto no encontrado");
                return "redirect:/superAdmin/productos";
            }

            String nombreProducto = producto.getNombre();

            // Verificar permiso específico para eliminar
            if (!tienePermisoEspecifico(session, "PRODUCTO_ELIMINAR")) {
                redirectAttributes.addFlashAttribute("error", "No tienes permiso para eliminar productos");
                return "redirect:/superAdmin/productos";
            }

            // Eliminar de la base de datos
            productoService.eliminar(id);

            redirectAttributes.addFlashAttribute("success",
                    "Producto '" + nombreProducto + "' eliminado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al eliminar el producto: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/productos";
    }

    // =========================================
    // 🔷 GESTIÓN DE CATEGORÍAS
    // =========================================

    @GetMapping("/categorias")
    public String gestionCategorias(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);
        model.addAttribute("categorias", categoriaService.listarTodas());

        return "superAdmin/gestion-categorias";
    }

    @GetMapping("/categorias/{id}")
    @ResponseBody
    public ResponseEntity<Categoria> obtenerCategoria(@PathVariable int id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        Categoria categoria = categoriaService.obtenerPorId(id);
        if (categoria == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(categoria);
    }

    @PostMapping("/categorias/guardar")
    public String guardarCategoria(
            @RequestParam(value = "id", defaultValue = "0") int id,
            @RequestParam("nombre") String nombre,
            @RequestParam(value = "descripcion", required = false) String descripcion,
            @RequestParam(value = "imagen", required = false) String imagen,
            @RequestParam(value = "imagenFile", required = false) MultipartFile imagenFile,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            // Validación
            if (nombre == null || nombre.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El nombre de la categoría es obligatorio");
                return "redirect:/superAdmin/categorias";
            }

            Categoria categoria;
            boolean esNueva = (id == 0);

            if (esNueva) {
                categoria = new Categoria();
                categoria.setActiva(true);
            } else {
                categoria = categoriaService.obtenerPorId(id);
                if (categoria == null) {
                    redirectAttributes.addFlashAttribute("error", "Categoría no encontrada");
                    return "redirect:/superAdmin/categorias";
                }
            }

            // Actualizar datos
            categoria.setNombre(nombre.trim());
            categoria.setDescripcion(descripcion != null ? descripcion.trim() : "");

            // Procesar imagen
            if (imagenFile != null && !imagenFile.isEmpty()) {
                // Eliminar imagen anterior si existe
                if (categoria.getImagen() != null && !categoria.getImagen().isEmpty()) {
                    eliminarImagen(categoria.getImagen(), UPLOAD_DIR_CATEGORIAS);
                }
                String rutaImagen = guardarImagen(imagenFile, UPLOAD_DIR_CATEGORIAS, "/img/categorias/");
                categoria.setImagen(rutaImagen);
            } else if (imagen != null && !imagen.trim().isEmpty()) {
                categoria.setImagen(imagen.trim());
            }

            // Guardar
            categoriaService.guardar(categoria);

            redirectAttributes.addFlashAttribute("success",
                    esNueva ? "Categoría '" + nombre + "' creada exitosamente"
                            : "Categoría '" + nombre + "' actualizada exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al guardar la categoría: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/categorias";
    }

    @PostMapping("/categorias/toggle-activa/{id}")
    @ResponseBody
    public ResponseEntity<String> toggleCategoriaActiva(@PathVariable int id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).body("Sin permisos");
        }

        try {
            Categoria categoria = categoriaService.obtenerPorId(id);
            if (categoria == null) {
                return ResponseEntity.notFound().build();
            }

            categoria.setActiva(!categoria.isActiva());
            categoriaService.guardar(categoria);

            return ResponseEntity.ok("Estado actualizado");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Error al actualizar");
        }
    }

    @PostMapping("/categorias/eliminar/{id}")
    @ResponseBody
    public ResponseEntity<String> eliminarCategoria(@PathVariable int id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).body("Sin permisos");
        }

        try {
            Categoria categoria = categoriaService.obtenerPorId(id);
            if (categoria == null) {
                return ResponseEntity.notFound().build();
            }

            // Verificar que no tenga productos asociados
            if (categoria.getCantidadProductos() > 0) {
                return ResponseEntity.status(400)
                        .body("No se puede eliminar una categoría con productos asociados");
            }

            // Eliminar imagen si existe
            if (categoria.getImagen() != null && !categoria.getImagen().isEmpty()) {
                eliminarImagen(categoria.getImagen(), UPLOAD_DIR_CATEGORIAS);
            }

            categoriaService.eliminar(id);
            return ResponseEntity.ok("Categoría eliminada");

        } catch (Exception e) {
            return ResponseEntity.status(500).body("Error al eliminar");
        }
    }

    // =========================================
    // 🔷 GESTIÓN DE USUARIOS
    // =========================================

    @GetMapping("/usuarios")
    public String gestionUsuarios(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);

        try {
            // ✅ CARGAR USUARIOS CON ROLES
            List<Usuario> usuarios = usuarioService.obtenerTodos();
            System.out.println("DEBUG - Usuarios encontrados: " + usuarios.size());

            // ✅ DEBUG DETALLADO
            for (Usuario u : usuarios) {
                System.out.println("DEBUG - Usuario: " + u.getNombres() + " " + u.getApellidoPaterno() +
                        " | Roles: " + (u.getRoles() != null ? u.getRoles().size() : 0));
                if (u.getRoles() != null) {
                    u.getRoles().forEach(rol -> System.out.println("  - " + rol.getNombre()));
                }
            }

            model.addAttribute("usuarios", usuarios);

            // Calcular estadísticas
            long usuariosConTelefono = usuarios.stream()
                    .filter(u -> u.getNumero() != null && !u.getNumero().trim().isEmpty())
                    .count();

            long usuariosConDireccion = usuarios.stream()
                    .filter(u -> u.getDireccion1() != null && !u.getDireccion1().trim().isEmpty())
                    .count();

            long usuariosConGenero = usuarios.stream()
                    .filter(u -> u.getGenero() != null && !u.getGenero().trim().isEmpty())
                    .count();

            model.addAttribute("usuariosConTelefono", usuariosConTelefono);
            model.addAttribute("usuariosConDireccion", usuariosConDireccion);
            model.addAttribute("usuariosConGenero", usuariosConGenero);

            return "superAdmin/gestion-usuarios";

        } catch (Exception e) {
            System.err.println("ERROR en gestión usuarios: " + e.getMessage());
            e.printStackTrace();

            model.addAttribute("usuarios", new ArrayList<>());
            model.addAttribute("usuariosConTelefono", 0L);
            model.addAttribute("usuariosConDireccion", 0L);
            model.addAttribute("usuariosConGenero", 0L);
            model.addAttribute("error", "Error al cargar usuarios: " + e.getMessage());

            return "superAdmin/gestion-usuarios";
        }
    }

    @GetMapping("/usuarios/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> obtenerUsuario(@PathVariable Long id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        try {
            Optional<Usuario> usuarioOpt = usuarioService.obtenerPorId(id);
            if (usuarioOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            Usuario usuario = usuarioOpt.get();

            // ✅ CREAR MAPA CON TODOS LOS DATOS NECESARIOS
            Map<String, Object> usuarioData = new HashMap<>();
            usuarioData.put("id", usuario.getId());
            usuarioData.put("user", usuario.getUser());
            usuarioData.put("nombres", usuario.getNombres());
            usuarioData.put("apellidoPaterno", usuario.getApellidoPaterno());
            usuarioData.put("apellidoMaterno", usuario.getApellidoMaterno());
            usuarioData.put("correo", usuario.getCorreo());
            usuarioData.put("numero", usuario.getNumero());
            usuarioData.put("genero", usuario.getGenero());
            usuarioData.put("direccion1", usuario.getDireccion1());
            usuarioData.put("direccion2", usuario.getDireccion2());
            usuarioData.put("dni", usuario.getDni());
            usuarioData.put("tipoDoc", usuario.getTipoDoc());
            usuarioData.put("fechaNacimiento", usuario.getFechaNacimiento());
            usuarioData.put("fechaRegistro", usuario.getFechaRegistro());

            // ✅ CARGAR ROLES EXPLÍCITAMENTE
            if (usuario.getRoles() != null) {
                List<Map<String, Object>> rolesData = usuario.getRoles().stream()
                        .map(rol -> {
                            Map<String, Object> rolData = new HashMap<>();
                            rolData.put("id", rol.getId());
                            rolData.put("nombre", rol.getNombre());
                            rolData.put("descripcion", rol.getDescripcion());
                            return rolData;
                        })
                        .collect(Collectors.toList());
                usuarioData.put("roles", rolesData);
            } else {
                usuarioData.put("roles", new ArrayList<>());
            }

            return ResponseEntity.ok(usuarioData);

        } catch (Exception e) {
            System.err.println("Error en obtenerUsuario: " + e.getMessage());
            return ResponseEntity.status(500).build();
        }
    }

    @PostMapping("/usuarios/editar")
    public String editarUsuario(
            @RequestParam("id") Long id,
            @RequestParam("nombres") String nombres,
            @RequestParam("apellidoPaterno") String apellidoPaterno,
            @RequestParam(value = "apellidoMaterno", required = false) String apellidoMaterno,
            @RequestParam("correo") String correo,
            @RequestParam("user") String user, // ✅ AGREGAR CAMPO USER
            @RequestParam(value = "numero", required = false) String numero,
            @RequestParam(value = "genero", required = false) String genero,
            @RequestParam(value = "direccion1", required = false) String direccion1,
            @RequestParam(value = "direccion2", required = false) String direccion2,
            @RequestParam(value = "tipoDoc", required = false) String tipoDoc,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Usuario usuario = usuarioService.obtenerPorId(id)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

            // Validaciones
            if (nombres == null || nombres.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El nombre es obligatorio");
                return "redirect:/superAdmin/usuarios";
            }

            if (apellidoPaterno == null || apellidoPaterno.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El apellido paterno es obligatorio");
                return "redirect:/superAdmin/usuarios";
            }

            if (correo == null || correo.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El correo es obligatorio");
                return "redirect:/superAdmin/usuarios";
            }

            if (user == null || user.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El usuario es obligatorio");
                return "redirect:/superAdmin/usuarios";
            }

            // Verificar si el correo ya existe en otro usuario
            if (!usuario.getCorreo().equals(correo) && usuarioService.existeCorreo(correo)) {
                redirectAttributes.addFlashAttribute("error", "El correo ya está registrado");
                return "redirect:/superAdmin/usuarios";
            }

            // Verificar si el usuario ya existe en otro usuario
            if (!usuario.getUser().equals(user) && usuarioService.existeUser(user)) {
                redirectAttributes.addFlashAttribute("error", "El nombre de usuario ya está registrado");
                return "redirect:/superAdmin/usuarios";
            }

            // Actualizar datos
            usuario.setNombres(nombres.trim());
            usuario.setApellidoPaterno(apellidoPaterno.trim());
            usuario.setApellidoMaterno(apellidoMaterno != null ? apellidoMaterno.trim() : null);
            usuario.setCorreo(correo.trim());
            usuario.setUser(user.trim()); // ✅ ACTUALIZAR USER
            usuario.setNumero(numero != null ? numero.trim() : null);
            usuario.setGenero(genero != null && !genero.isEmpty() ? genero : null);
            usuario.setDireccion1(direccion1 != null ? direccion1.trim() : null);
            usuario.setDireccion2(direccion2 != null ? direccion2.trim() : null);

            // Actualizar tipoDoc si se proporciona
            if (tipoDoc != null && !tipoDoc.isEmpty()) {
                try {
                    usuario.setTipoDoc(TipoDoc.valueOf(tipoDoc));
                } catch (IllegalArgumentException e) {
                    System.err.println("TipoDoc no válido: " + tipoDoc);
                }
            }

            usuarioService.actualizarUsuario(usuario);

            redirectAttributes.addFlashAttribute("success",
                    "Usuario '" + nombres + "' actualizado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al actualizar el usuario: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/usuarios";
    }

    @GetMapping("/usuarios/{id}/roles")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> obtenerUsuarioConRoles(@PathVariable Long id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        try {
            Optional<Usuario> usuarioOpt = usuarioService.obtenerPorId(id);
            if (usuarioOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            Usuario usuario = usuarioOpt.get();

            // Crear respuesta con datos del usuario y sus roles
            Map<String, Object> response = new HashMap<>();
            response.put("id", usuario.getId());
            response.put("nombres", usuario.getNombres());
            response.put("apellidoPaterno", usuario.getApellidoPaterno());

            // Cargar roles
            if (usuario.getRoles() != null) {
                List<Map<String, Object>> rolesData = usuario.getRoles().stream()
                        .map(rol -> {
                            Map<String, Object> rolData = new HashMap<>();
                            rolData.put("id", rol.getId());
                            rolData.put("nombre", rol.getNombre());
                            rolData.put("descripcion", rol.getDescripcion());
                            return rolData;
                        })
                        .collect(Collectors.toList());
                response.put("roles", rolesData);
            } else {
                response.put("roles", new ArrayList<>());
            }

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            System.err.println("Error en obtenerUsuarioConRoles: " + e.getMessage());
            return ResponseEntity.status(500).build();
        }
    }

    @GetMapping("/usuarios/eliminar/{id}")
    public String eliminarUsuario(
            @PathVariable Long id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Usuario usuarioActual = (Usuario) session.getAttribute("usuario");

            // No permitir que el super admin se elimine a sí mismo
            if (usuarioActual.getId().equals(id)) {
                redirectAttributes.addFlashAttribute("error",
                        "No puedes eliminar tu propia cuenta");
                return "redirect:/superAdmin/usuarios";
            }

            Usuario usuario = usuarioService.obtenerPorId(id)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

            String nombreUsuario = usuario.getNombres() + " " + usuario.getApellidoPaterno();

            usuarioService.eliminarUsuario(id);

            redirectAttributes.addFlashAttribute("success",
                    "Usuario '" + nombreUsuario + "' eliminado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al eliminar el usuario: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/usuarios";
    }

    // =========================================
    // 🔷 GESTIÓN DE ROLES
    // =========================================

    @Autowired
    private RolService rolService;

    @GetMapping("/roles")
    public String gestionRoles(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);
        model.addAttribute("roles", rolService.obtenerTodos());

        return "superAdmin/gestion-roles";
    }

    @GetMapping("/roles/todos")
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> obtenerTodosLosRoles(HttpSession session) {
        System.out.println("🔍 [DEBUG] Accediendo a /roles/todos");

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            System.out.println("❌ [DEBUG] Sin permisos para /roles/todos");
            return ResponseEntity.status(403).build();
        }

        try {
            List<Rol> roles = rolService.obtenerTodos();
            System.out.println("✅ [DEBUG] Roles encontrados: " + roles.size());

            // ✅ CREAR DTO MANUALMENTE para evitar problemas de serialización
            List<Map<String, Object>> rolesDTO = new ArrayList<>();

            for (Rol rol : roles) {
                Map<String, Object> rolData = new HashMap<>();
                rolData.put("id", rol.getId());
                rolData.put("nombre", rol.getNombre());
                rolData.put("descripcion", rol.getDescripcion());

                // ✅ Evitar la serialización de relaciones problemáticas
                if (rol.getPermisos() != null) {
                    List<Map<String, String>> permisosData = rol.getPermisos().stream()
                            .map(permiso -> {
                                Map<String, String> permisoData = new HashMap<>();
                                permisoData.put("id", permiso.getId().toString());
                                permisoData.put("codigo", permiso.getCodigo());
                                permisoData.put("descripcion", permiso.getDescripcion());
                                return permisoData;
                            })
                            .collect(Collectors.toList());
                    rolData.put("permisos", permisosData);
                } else {
                    rolData.put("permisos", new ArrayList<>());
                }

                rolesDTO.add(rolData);
            }

            System.out.println("✅ [DEBUG] Roles DTO creados: " + rolesDTO.size());
            return ResponseEntity.ok(rolesDTO);

        } catch (Exception e) {
            System.err.println("❌ [DEBUG] Error en /roles/todos: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(500).build();
        }
    }

    @GetMapping("/roles/{id}")
    @ResponseBody
    public ResponseEntity<Rol> obtenerRol(@PathVariable Long id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        Optional<Rol> rol = rolService.obtenerPorId(id);
        if (rol.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(rol.get());
    }

    @PostMapping("/roles/crear")
    public String crearRol(
            @RequestParam("nombre") String nombre,
            @RequestParam(value = "descripcion", required = false) String descripcion,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            // Validación
            if (nombre == null || nombre.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "El nombre del rol es obligatorio");
                return "redirect:/superAdmin/roles";
            }

            // Asegurar que empiece con ROLE_
            String nombreRol = nombre.trim();
            if (!nombreRol.startsWith("ROLE_")) {
                nombreRol = "ROLE_" + nombreRol;
            }

            // Verificar si ya existe
            if (rolService.existePorNombre(nombreRol)) {
                redirectAttributes.addFlashAttribute("error", "Ya existe un rol con ese nombre");
                return "redirect:/superAdmin/roles";
            }

            Rol nuevoRol = new Rol();
            nuevoRol.setNombre(nombreRol);
            nuevoRol.setDescripcion(descripcion != null ? descripcion.trim() : "");

            rolService.crearRol(nuevoRol);

            redirectAttributes.addFlashAttribute("success",
                    "Rol '" + nombreRol + "' creado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al crear el rol: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/roles";
    }

    @PostMapping("/roles/editar")
    public String editarRol(
            @RequestParam("id") Long id,
            @RequestParam(value = "descripcion", required = false) String descripcion,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Rol rol = new Rol();
            rol.setDescripcion(descripcion != null ? descripcion.trim() : "");

            rolService.actualizarRol(id, rol);

            redirectAttributes.addFlashAttribute("success",
                    "Rol actualizado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al actualizar el rol: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/roles";
    }

    @GetMapping("/roles/eliminar/{id}")
    public String eliminarRol(
            @PathVariable Long id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Rol rol = rolService.obtenerPorId(id)
                    .orElseThrow(() -> new RuntimeException("Rol no encontrado"));

            String nombreRol = rol.getNombre();

            rolService.eliminarRol(id);

            redirectAttributes.addFlashAttribute("success",
                    "Rol '" + nombreRol + "' eliminado exitosamente");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al eliminar el rol: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/roles";
    }

    @PostMapping("/usuarios/{usuarioId}/asignar-rol/{rolId}")
    @ResponseBody
    public ResponseEntity<String> asignarRol(
            @PathVariable Long usuarioId,
            @PathVariable Long rolId,
            HttpSession session) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).body("Sin permisos");
        }

        try {
            usuarioService.asignarRol(usuarioId, rolId);
            return ResponseEntity.ok("Rol asignado exitosamente");
        } catch (Exception e) {
            return ResponseEntity.status(400).body(e.getMessage());
        }
    }

    @PostMapping("/usuarios/{usuarioId}/remover-rol/{rolId}")
    @ResponseBody
    public ResponseEntity<String> removerRol(
            @PathVariable Long usuarioId,
            @PathVariable Long rolId,
            HttpSession session) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).body("Sin permisos");
        }

        try {
            usuarioService.removerRol(usuarioId, rolId);
            return ResponseEntity.ok("Rol removido exitosamente");
        } catch (Exception e) {
            return ResponseEntity.status(400).body(e.getMessage());
        }
    }

    // =========================================
    // 🔷 GESTIÓN DE RESEÑAS
    // =========================================

    @Autowired
    private ResenaService resenaService;

    @GetMapping("/resenas")
    public String gestionResenas(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);

        try {
            List<Resena> todasResenas = resenaService.obtenerTodasLasResenas();
            model.addAttribute("resenas", todasResenas);

            // Preparar DTOs para evitar problemas de lazy loading
            List<ResenaDTO> resenasDTO = todasResenas.stream()
                    .map(r -> new ResenaDTO(
                            r.getId(),
                            r.getCalificacion(),
                            r.getComentario(),
                            r.getEstado(),
                            r.getFecha(),
                            r.getUsuario().getId(),
                            r.getUsuario().getNombres() + " " + r.getUsuario().getApellidoPaterno(),
                            r.getProducto().getId(),
                            r.getProducto().getNombre()))
                    .toList();

            model.addAttribute("resenas", resenasDTO);

            // Estadísticas
            long pendientes = todasResenas.stream()
                    .filter(r -> "PENDIENTE".equals(r.getEstado()))
                    .count();
            long aprobadas = todasResenas.stream()
                    .filter(r -> "APROBADA".equals(r.getEstado()))
                    .count();
            long rechazadas = todasResenas.stream()
                    .filter(r -> "RECHAZADA".equals(r.getEstado()))
                    .count();

            model.addAttribute("pendientes", pendientes);
            model.addAttribute("aprobadas", aprobadas);
            model.addAttribute("rechazadas", rechazadas);

        } catch (Exception e) {
            model.addAttribute("resenas", new ArrayList<>());
            model.addAttribute("pendientes", 0);
            model.addAttribute("aprobadas", 0);
            model.addAttribute("rechazadas", 0);
            e.printStackTrace();
        }

        return "superAdmin/gestion-resenas";
    }

    @PostMapping("/resenas/cambiar-estado")
    public String cambiarEstadoResena(
            @RequestParam("id") Long id,
            @RequestParam("estado") String estado,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Resena resena = resenaService.obtenerPorId(id)
                    .orElseThrow(() -> new RuntimeException("Reseña no encontrada"));

            if (!"APROBADA".equals(estado) && !"RECHAZADA".equals(estado)) {
                throw new RuntimeException("Estado no válido");
            }

            resena.setEstado(estado);
            resenaService.guardarResena(resena);

            String mensaje = "APROBADA".equals(estado)
                    ? "Reseña aprobada exitosamente"
                    : "Reseña rechazada exitosamente";

            redirectAttributes.addFlashAttribute("success", mensaje);

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al cambiar el estado de la reseña: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/resenas";
    }

    // DTO para evitar lazy loading en las vistas
    public static class ResenaDTO {
        private Long id;
        private Integer calificacion;
        private String comentario;
        private String estado;
        private java.time.LocalDateTime fecha;
        private Long usuarioId;
        private String usuarioNombre;
        private Integer productoId;
        private String productoNombre;

        public ResenaDTO(Long id, Integer calificacion, String comentario, String estado,
                java.time.LocalDateTime fecha, Long usuarioId, String usuarioNombre,
                Integer productoId, String productoNombre) {
            this.id = id;
            this.calificacion = calificacion;
            this.comentario = comentario;
            this.estado = estado;
            this.fecha = fecha;
            this.usuarioId = usuarioId;
            this.usuarioNombre = usuarioNombre;
            this.productoId = productoId;
            this.productoNombre = productoNombre;
        }

        // Getters
        public Long getId() {
            return id;
        }

        public Integer getCalificacion() {
            return calificacion;
        }

        public String getComentario() {
            return comentario;
        }

        public String getEstado() {
            return estado;
        }

        public java.time.LocalDateTime getFecha() {
            return fecha;
        }

        public Long getUsuarioId() {
            return usuarioId;
        }

        public String getUsuarioNombre() {
            return usuarioNombre;
        }

        public Integer getProductoId() {
            return productoId;
        }

        public String getProductoNombre() {
            return productoNombre;
        }
    }

    // =========================================
    // 🔷 GESTIÓN DE COMPRAS
    // =========================================

    @GetMapping("/compras")
    public String gestionCompras(HttpSession session, Model model) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        Usuario usuario = (Usuario) session.getAttribute("usuario");
        model.addAttribute("usuario", usuario);

        try {
            // Obtener todas las compras
            List<Compra> todasCompras = compraService.obtenerTodasLasCompras();
            model.addAttribute("compras", todasCompras);

            // Calcular estadísticas por estado
            long pendientes = todasCompras.stream()
                    .filter(c -> c.getEstado() == EstadoCompra.PENDIENTE)
                    .count();
            long confirmadas = todasCompras.stream()
                    .filter(c -> c.getEstado() == EstadoCompra.CONFIRMADA)
                    .count();
            long enviadas = todasCompras.stream()
                    .filter(c -> c.getEstado() == EstadoCompra.ENVIADA)
                    .count();
            long entregadas = todasCompras.stream()
                    .filter(c -> c.getEstado() == EstadoCompra.ENTREGADA)
                    .count();

            model.addAttribute("pendientes", pendientes);
            model.addAttribute("confirmadas", confirmadas);
            model.addAttribute("enviadas", enviadas);
            model.addAttribute("entregadas", entregadas);

        } catch (Exception e) {
            model.addAttribute("compras", new ArrayList<>());
            model.addAttribute("pendientes", 0L);
            model.addAttribute("confirmadas", 0L);
            model.addAttribute("enviadas", 0L);
            model.addAttribute("entregadas", 0L);
            model.addAttribute("error", "Error al cargar las compras: " + e.getMessage());
            e.printStackTrace();
        }

        return "superAdmin/gestion-compras";
    }

    @GetMapping("/compras/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> obtenerDetalleCompra(@PathVariable Long id, HttpSession session) {
        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return ResponseEntity.status(403).build();
        }

        try {
            Compra compra = compraService.obtenerCompraPorId(id);
            if (compra == null) {
                return ResponseEntity.notFound().build();
            }

            // Crear respuesta con datos completos
            Map<String, Object> response = new HashMap<>();
            response.put("id", compra.getId());
            response.put("fechaCompra", compra.getFechaCompra());
            response.put("subtotal", compra.getSubtotal());
            response.put("igv", compra.getIgv());
            response.put("costoEnvio", compra.getCostoEnvio());
            response.put("total", compra.getTotal());
            response.put("metodoPago", compra.getMetodoPago());
            response.put("estado", compra.getEstado().toString());
            response.put("direccionEntrega", compra.getDireccionEntrega());
            response.put("numeroSeguimiento", compra.getNumeroSeguimiento());

            // Datos del usuario
            Map<String, Object> usuarioData = new HashMap<>();
            usuarioData.put("id", compra.getUsuario().getId());
            usuarioData.put("nombres", compra.getUsuario().getNombres());
            usuarioData.put("apellidoPaterno", compra.getUsuario().getApellidoPaterno());
            usuarioData.put("correo", compra.getUsuario().getCorreo());
            usuarioData.put("numero", compra.getUsuario().getNumero());
            response.put("usuario", usuarioData);

            // Detalles de productos
            List<Map<String, Object>> detallesData = new ArrayList<>();
            if (compra.getDetalles() != null) {
                for (DetalleCompra detalle : compra.getDetalles()) {
                    Map<String, Object> detalleMap = new HashMap<>();
                    detalleMap.put("productoId", detalle.getProducto().getId());
                    detalleMap.put("productoNombre", detalle.getProducto().getNombre());
                    detalleMap.put("productoImagen", detalle.getProducto().getImagen());
                    detalleMap.put("cantidad", detalle.getCantidad());
                    detalleMap.put("precioUnitario", detalle.getPrecioUnitario());
                    detalleMap.put("subtotal", detalle.getSubtotal());
                    detallesData.add(detalleMap);
                }
            }
            response.put("detalles", detallesData);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            System.err.println("Error al obtener detalle de compra: " + e.getMessage());
            return ResponseEntity.status(500).build();
        }
    }

    @PostMapping("/compras/actualizar-estado")
    public String actualizarEstadoCompra(
            @RequestParam("id") Long id,
            @RequestParam("estado") String estado,
            @RequestParam(value = "numeroSeguimiento", required = false) String numeroSeguimiento,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            EstadoCompra nuevoEstado = EstadoCompra.valueOf(estado);
            compraService.actualizarEstado(id, nuevoEstado);

            // Si el nuevo estado es ENVIADA y se proporcionó número de seguimiento
            if (nuevoEstado == EstadoCompra.ENVIADA && numeroSeguimiento != null && !numeroSeguimiento.trim().isEmpty()) {
                compraService.asignarNumeroSeguimiento(id, numeroSeguimiento.trim());
            }

            String mensaje = "Estado de compra #" + id + " actualizado a " + estado;
            if (nuevoEstado == EstadoCompra.CONFIRMADA) {
                mensaje += ". El stock de los productos ha sido actualizado.";
            }
            
            redirectAttributes.addFlashAttribute("success", mensaje);

        } catch (RuntimeException e) {
            // Capturar errores específicos de stock insuficiente
            if (e.getMessage().contains("Stock insuficiente")) {
                redirectAttributes.addFlashAttribute("error", 
                    "⚠️ " + e.getMessage() + ". No se pudo confirmar la compra.");
            } else {
                redirectAttributes.addFlashAttribute("error",
                    "Error al actualizar el estado: " + e.getMessage());
            }
            e.printStackTrace();
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al actualizar el estado: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/compras";
    }

    @GetMapping("/compras/eliminar/{id}")
    public String eliminarCompra(
            @PathVariable Long id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (!tienePermiso(session, "ROLE_SUPER_ADMIN")) {
            return "redirect:/acceso-denegado";
        }

        try {
            Compra compra = compraService.obtenerCompraPorId(id);
            if (compra == null) {
                redirectAttributes.addFlashAttribute("error", "Compra no encontrada");
                return "redirect:/superAdmin/compras";
            }

            // Aquí podrías implementar lógica para eliminar o marcar como cancelada
            // Por ahora, solo mostramos un mensaje
            redirectAttributes.addFlashAttribute("warning",
                    "La eliminación de compras está deshabilitada por seguridad. Cambia el estado a CANCELADA en su lugar.");

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error",
                    "Error al eliminar la compra: " + e.getMessage());
            e.printStackTrace();
        }

        return "redirect:/superAdmin/compras";
    }

    // =========================================
    // 🔷 MÉTODOS AUXILIARES PARA IMÁGENES
    // =========================================

    /**
     * Guarda una imagen en el servidor y retorna la ruta relativa
     */
    private String guardarImagen(MultipartFile file, String uploadDir, String urlPrefix) throws IOException {
        if (file.isEmpty()) {
            return null;
        }

        // Crear directorio si no existe
        File directorio = new File(uploadDir);
        if (!directorio.exists()) {
            directorio.mkdirs();
        }

        // Generar nombre único para el archivo
        String nombreOriginal = file.getOriginalFilename();
        String extension = nombreOriginal.substring(nombreOriginal.lastIndexOf("."));
        String nombreUnico = UUID.randomUUID().toString() + extension;

        // Guardar el archivo
        Path rutaCompleta = Paths.get(uploadDir + nombreUnico);
        Files.write(rutaCompleta, file.getBytes());

        // Retornar ruta relativa para la base de datos
        return urlPrefix + nombreUnico;
    }

    /**
     * Elimina una imagen del servidor
     */
    private void eliminarImagen(String rutaImagen, String uploadDir) {
        try {
            if (rutaImagen != null && !rutaImagen.isEmpty()) {
                // Extraer solo el nombre del archivo de la ruta
                String nombreArchivo = rutaImagen.substring(rutaImagen.lastIndexOf("/") + 1);
                Path rutaCompleta = Paths.get(uploadDir + nombreArchivo);
                Files.deleteIfExists(rutaCompleta);
            }
        } catch (IOException e) {
            System.err.println("Error al eliminar imagen: " + e.getMessage());
        }
    }
}