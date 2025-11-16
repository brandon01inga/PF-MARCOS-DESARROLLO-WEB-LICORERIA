// licoreriaApp/src/main/java/com/example/licoreriaApp/config/DataInitializer.java
package com.example.licoreriaApp.config;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.example.licoreriaApp.model.Categoria;
import com.example.licoreriaApp.model.Producto;
import com.example.licoreriaApp.model.Rol;
import com.example.licoreriaApp.model.Usuario;
import com.example.licoreriaApp.repository.CategoriaRepository;
import com.example.licoreriaApp.repository.ProductoRepository;
import com.example.licoreriaApp.repository.UsuarioRepository;
import com.example.licoreriaApp.service.PermisoService;
import com.example.licoreriaApp.service.RolService;
import com.example.licoreriaApp.service.UsuarioService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.transaction.Transactional;

@Component
public class DataInitializer implements ApplicationListener<ApplicationReadyEvent> {

    private final CategoriaRepository categoriaRepository;
    private final ProductoRepository productoRepository;
    private final UsuarioRepository usuarioRepository;

    @Autowired
    private RolService rolService;

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private PermisoService permisoService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    public DataInitializer(CategoriaRepository categoriaRepository,
            ProductoRepository productoRepository,
            UsuarioRepository usuarioRepository) {
        this.categoriaRepository = categoriaRepository;
        this.productoRepository = productoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    @Transactional
    public void onApplicationEvent(ApplicationReadyEvent event) {
        System.out.println("==============================================");
        System.out.println("🔧 INICIANDO SISTEMA DE ROLES Y PERMISOS");
        System.out.println("==============================================");

        try {
            // Primero inicializar permisos y roles
            inicializarPermisosYRoles();

            // Luego crear usuarios de prueba para cada rol
            crearUsuariosPorRol();

            // Finalmente cargar datos normales
            cargarDatosIniciales();

            System.out.println("\n==============================================");
            System.out.println("✅ SISTEMA INICIALIZADO CORRECTAMENTE");
            System.out.println("==============================================\n");

        } catch (Exception e) {
            System.err.println("\n❌ ERROR AL INICIALIZAR EL SISTEMA: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void inicializarPermisosYRoles() {
        try {
            // 1. Inicializar permisos básicos
            System.out.println("\n🔐 Paso 1: Inicializando permisos básicos...");
            permisoService.inicializarPermisosBasicos();

            // 2. Inicializar roles del sistema
            System.out.println("\n📋 Paso 2: Inicializando roles del sistema...");
            rolService.inicializarRoles();

            // 3. Asignar permisos a cada rol según la estructura del Código 1
            System.out.println("\n👑 Paso 3: Configurando permisos para SUPER_ADMIN...");
            asignarPermisosSuperAdmin();

            System.out.println("\n🛡️ Paso 4: Configurando permisos para ADMIN...");
            asignarPermisosAdmin();

            System.out.println("\n📦 Paso 5: Configurando permisos para ENCARGADO_PRODUCTOS...");
            asignarPermisosEncargadoProductos();

            System.out.println("\n💰 Paso 6: Configurando permisos para ENCARGADO_VENTAS...");
            asignarPermisosEncargadoVentas();

            System.out.println("\n👤 Paso 7: Configurando permisos para CLIENTE...");
            asignarPermisosCliente();

        } catch (Exception e) {
            System.err.println("❌ Error inicializando permisos y roles: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void asignarPermisosSuperAdmin() {
        Optional<Rol> rolOpt = rolService.obtenerPorNombre("ROLE_SUPER_ADMIN");
        if (rolOpt.isEmpty()) {
            System.err.println("⚠️  Rol ROLE_SUPER_ADMIN no encontrado");
            return;
        }

        Rol rol = rolOpt.get();

        // Super Admin tiene TODOS los permisos
        List<com.example.licoreriaApp.model.Permiso> todosPermisos = permisoService.obtenerTodos();
        rol.setPermisos(new java.util.ArrayList<>(todosPermisos));

        // ✅ USAR actualizarRol en lugar de crearRol
        rolService.actualizarRol(rol.getId(), rol);

        System.out.println("✅ Permisos asignados a SUPER_ADMIN: TODOS (" + todosPermisos.size() + " permisos)");
    }

    private void asignarPermisosAdmin() {
        Optional<Rol> rolOpt = rolService.obtenerPorNombre("ROLE_ADMIN");
        if (rolOpt.isEmpty()) {
            System.err.println("⚠️  Rol ROLE_ADMIN no encontrado");
            return;
        }

        Rol rol = rolOpt.get();

        // Permisos específicos para ADMIN
        String[] permisosAdmin = {
                "USUARIO_VER", "USUARIO_CREAR", "USUARIO_EDITAR", "USUARIO_ELIMINAR",
                "ROL_VER", "ROL_CREAR", "ROL_EDITAR", "ROL_ELIMINAR", "ROL_ASIGNAR",
                "PERMISO_VER", "PERMISO_ASIGNAR",
        };

        List<com.example.licoreriaApp.model.Permiso> permisos = permisoService.obtenerTodos().stream()
                .filter(permiso -> Arrays.asList(permisosAdmin).contains(permiso.getCodigo()))
                .collect(Collectors.toList());

        rol.setPermisos(permisos);

        // ✅ USAR actualizarRol en lugar de crearRol
        rolService.actualizarRol(rol.getId(), rol);

        System.out.println("✅ Permisos asignados a ADMIN: " + permisos.size() + " permisos");
    }

    private void asignarPermisosEncargadoProductos() {
        Optional<Rol> rolOpt = rolService.obtenerPorNombre("ROLE_ENCARGADO_PRODUCTOS");
        if (rolOpt.isEmpty()) {
            System.err.println("⚠️  Rol ROLE_ENCARGADO_PRODUCTOS no encontrado");
            return;
        }

        Rol rol = rolOpt.get();

        // Permisos específicos para ENCARGADO_PRODUCTOS (como en el Código 1)
        String[] permisosEncargado = {
                "PRODUCTO_VER", "PRODUCTO_CREAR", "PRODUCTO_EDITAR", "PRODUCTO_ELIMINAR",
                "CATEGORIA_VER", "CATEGORIA_CREAR", "CATEGORIA_EDITAR", "CATEGORIA_ELIMINAR",
                "REPORTE_VER"
        };

        List<com.example.licoreriaApp.model.Permiso> permisos = permisoService.obtenerTodos().stream()
                .filter(permiso -> Arrays.asList(permisosEncargado).contains(permiso.getCodigo()))
                .collect(Collectors.toList());

        rol.setPermisos(permisos);
        rolService.crearRol(rol);

        System.out.println("✅ Permisos asignados a ENCARGADO_PRODUCTOS: " + permisos.size() + " permisos");
    }

    private void asignarPermisosEncargadoVentas() {
        Optional<Rol> rolOpt = rolService.obtenerPorNombre("ROLE_ENCARGADO_VENTAS");
        if (rolOpt.isEmpty()) {
            System.err.println("⚠️  Rol ROLE_ENCARGADO_VENTAS no encontrado");
            return;
        }

        Rol rol = rolOpt.get();

        // Permisos específicos para ENCARGADO_VENTAS (como en el Código 1)
        String[] permisosVentas = {
                "VENTA_VER", "VENTA_CREAR", "VENTA_CANCELAR",
                "PRODUCTO_VER", "CATEGORIA_VER",
                "REPORTE_VER", "REPORTE_EXPORTAR"
        };

        List<com.example.licoreriaApp.model.Permiso> permisos = permisoService.obtenerTodos().stream()
                .filter(permiso -> Arrays.asList(permisosVentas).contains(permiso.getCodigo()))
                .collect(Collectors.toList());

        rol.setPermisos(permisos);
        rolService.crearRol(rol);

        System.out.println("✅ Permisos asignados a ENCARGADO_VENTAS: " + permisos.size() + " permisos");
    }

    private void asignarPermisosCliente() {
        Optional<Rol> rolOpt = rolService.obtenerPorNombre("ROLE_CLIENTE");
        if (rolOpt.isEmpty()) {
            System.err.println("⚠️  Rol ROLE_CLIENTE no encontrado");
            return;
        }

        Rol rol = rolOpt.get();

        // Permisos mínimos para CLIENTE (como en el Código 2)
        String[] permisosCliente = {
                "PRODUCTO_VER" // Solo puede ver productos
        };

        List<com.example.licoreriaApp.model.Permiso> permisos = permisoService.obtenerTodos().stream()
                .filter(permiso -> Arrays.asList(permisosCliente).contains(permiso.getCodigo()))
                .collect(Collectors.toList());

        rol.setPermisos(permisos);
        rolService.crearRol(rol);

        System.out.println("✅ Permisos asignados a CLIENTE: " + permisos.size() + " permisos");
    }

    private void crearUsuariosPorRol() {
        try {
            // 🔷 SUPER ADMIN (con la lógica de verificación del Código 1)
            crearSuperAdminSiNoExiste();

            // 🔷 ADMIN
            crearUsuarioSiNoExiste(
                    "admin@licoreria.com",
                    "admin",
                    "Juan",
                    "Administrador",
                    "11111111",
                    "ROLE_ADMIN");

            // 🔷 ENCARGADO DE PRODUCTOS
            crearUsuarioSiNoExiste(
                    "productos@licoreria.com",
                    "encargadoproductos",
                    "María",
                    "Gonzales",
                    "22222222",
                    "ROLE_ENCARGADO_PRODUCTOS");

            // 🔷 ENCARGADO DE VENTAS
            crearUsuarioSiNoExiste(
                    "ventas@licoreria.com",
                    "encargadoventas",
                    "Carlos",
                    "López",
                    "33333333",
                    "ROLE_ENCARGADO_VENTAS");

            // 🔷 CLIENTE (múltiples clientes)
            crearUsuarioSiNoExiste(
                    "cliente@licoreria.com",
                    "cliente",
                    "Ana",
                    "Martínez",
                    "44444444",
                    "ROLE_CLIENTE");

            crearUsuarioSiNoExiste(
                    "cliente2@licoreria.com",
                    "cliente2",
                    "Luis",
                    "Rodríguez",
                    "55555555",
                    "ROLE_CLIENTE");

            // 🔷 USUARIO CON MÚLTIPLES ROLES (Encargado de Productos + Ventas)
            crearUsuarioConMultiplesRoles(
                    "multiroles@licoreria.com",
                    "multiroles",
                    "Pedro",
                    "Ramírez",
                    "66666666",
                    Arrays.asList("ROLE_ENCARGADO_PRODUCTOS", "ROLE_ENCARGADO_VENTAS"));

            System.out.println("✅ Todos los usuarios de prueba creados exitosamente");

        } catch (Exception e) {
            System.err.println("❌ Error creando usuarios por rol: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Método para crear Super Admin (del Código 1)
    private void crearSuperAdminSiNoExiste() {
        String emailSuperAdmin = "superadmin@licoreria.com";

        if (usuarioService.existeCorreo(emailSuperAdmin)) {
            System.out.println("✅ Usuario Super Admin ya existe");
            return;
        }

        try {
            Usuario superAdmin = new Usuario();
            superAdmin.setUser("superadmin");
            superAdmin.setCorreo(emailSuperAdmin);
            superAdmin.setPassword("Admin123!"); // Será encriptado por el servicio
            superAdmin.setNombres("Super");
            superAdmin.setApellidoPaterno("Administrador");
            superAdmin.setDni("00000000");
            superAdmin.setNumero("999888777");
            superAdmin.setFechaRegistro(LocalDateTime.now());

            // Asignar rol SUPER_ADMIN
            Rol rolSuperAdmin = rolService.obtenerPorNombre("ROLE_SUPER_ADMIN")
                    .orElseThrow(() -> new RuntimeException("Rol SUPER_ADMIN no encontrado"));

            superAdmin.setRoles(new java.util.ArrayList<>());
            superAdmin.getRoles().add(rolSuperAdmin);

            usuarioService.registrarUsuario(superAdmin);

            System.out.println("✅ Usuario Super Admin creado exitosamente");
            System.out.println("   📧 Email: " + emailSuperAdmin);
            System.out.println("   🔑 Password: Admin123!");
            System.out.println("   ⚠️  CAMBIAR PASSWORD AL PRIMER LOGIN");

        } catch (Exception e) {
            System.err.println("❌ Error creando Super Admin: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void crearUsuarioSiNoExiste(String correo, String user, String nombres,
            String apellido, String dni, String rolNombre) {
        if (!usuarioService.existeCorreo(correo)) {
            try {
                Usuario usuario = new Usuario();
                usuario.setUser(generarUserUnico(user));
                usuario.setPassword("password123"); // Contraseña por defecto
                usuario.setCorreo(correo);
                usuario.setNombres(nombres);
                usuario.setApellidoPaterno(apellido);
                usuario.setDni(dni);
                usuario.setNumero("999888777");
                usuario.setFechaRegistro(LocalDateTime.now());

                // Obtener el rol específico
                Rol rol = rolService.obtenerPorNombre(rolNombre)
                        .orElseThrow(() -> new RuntimeException("Rol " + rolNombre + " no encontrado"));

                // Asignar solo ese rol
                usuario.setRoles(new java.util.ArrayList<>());
                usuario.getRoles().add(rol);

                // Registrar usando el servicio que codifica la contraseña
                Usuario usuarioGuardado = usuarioService.registrarUsuario(usuario);

                System.out.println("✅ Usuario " + rolNombre + " creado: " + correo + " / password123");
                System.out.println("   🔑 Roles asignados: " +
                        usuarioGuardado.getRoles().stream()
                                .map(Rol::getNombre)
                                .collect(Collectors.joining(", ")));

            } catch (Exception e) {
                System.err.println("❌ Error creando usuario " + correo + ": " + e.getMessage());
            }
        } else {
            System.out.println("ℹ️ Usuario " + correo + " ya existe");
        }
    }

    private void crearUsuarioConMultiplesRoles(String correo, String user, String nombres,
            String apellido, String dni, List<String> rolesNombres) {
        if (!usuarioService.existeCorreo(correo)) {
            try {
                Usuario usuario = new Usuario();
                usuario.setUser(generarUserUnico(user));
                usuario.setPassword("password123");
                usuario.setCorreo(correo);
                usuario.setNombres(nombres);
                usuario.setApellidoPaterno(apellido);
                usuario.setDni(dni);
                usuario.setNumero("999888777");
                usuario.setFechaRegistro(LocalDateTime.now());

                // Obtener y asignar múltiples roles
                usuario.setRoles(new java.util.ArrayList<>());
                for (String rolNombre : rolesNombres) {
                    Rol rol = rolService.obtenerPorNombre(rolNombre)
                            .orElseThrow(() -> new RuntimeException("Rol " + rolNombre + " no encontrado"));
                    usuario.getRoles().add(rol);
                }

                // Registrar usuario
                Usuario usuarioGuardado = usuarioService.registrarUsuario(usuario);

                System.out.println("✅ Usuario multi-roles creado: " + correo + " / password123");
                System.out.println("   🔑 Roles asignados: " +
                        usuarioGuardado.getRoles().stream()
                                .map(Rol::getNombre)
                                .collect(Collectors.joining(", ")));

            } catch (Exception e) {
                System.err.println("❌ Error creando usuario multi-roles " + correo + ": " + e.getMessage());
            }
        } else {
            System.out.println("ℹ️ Usuario " + correo + " ya existe");
        }
    }

    private String generarUserUnico(String baseUser) {
        String user = baseUser;
        int suffix = 1;
        while (usuarioService.existeUser(user)) {
            user = baseUser + suffix++;
        }
        return user;
    }

    private void cargarDatosIniciales() {
        ObjectMapper mapper = new ObjectMapper();

        try {
            // Cargar categorías
            if (categoriaRepository.count() == 0) {
                InputStream is = new ClassPathResource("static/data/categorias.json").getInputStream();
                JsonNode root = mapper.readTree(is);
                if (root.isArray()) {
                    Iterator<JsonNode> it = root.elements();
                    while (it.hasNext()) {
                        JsonNode n = it.next();
                        String nombre = n.path("nombre").asText(null);
                        if (nombre == null || nombre.isBlank()) {
                            continue;
                        }
                        // evitar duplicados por nombre
                        Categoria existente = categoriaRepository.findByNombre(nombre);
                        if (existente != null) {
                            continue;
                        }
                        Categoria c = new Categoria();
                        c.setNombre(nombre);
                        c.setDescripcion(n.path("descripcion").asText(null));
                        c.setImagen(n.path("imagen").asText(null));
                        c.setActiva(n.path("activa").asBoolean(true));
                        categoriaRepository.save(c);
                    }
                }
            }

            // Cargar productos
            if (productoRepository.count() == 0) {
                InputStream is = new ClassPathResource("static/data/productos.json").getInputStream();
                JsonNode root = mapper.readTree(is);
                if (root.isArray()) {
                    Iterator<JsonNode> it = root.elements();
                    while (it.hasNext()) {
                        JsonNode n = it.next();
                        String nombre = n.path("nombre").asText(null);
                        if (nombre == null || nombre.isBlank()) {
                            continue;
                        }
                        // evitar duplicados por nombre
                        boolean exists = productoRepository.findByNombreContainingIgnoreCase(nombre).stream()
                                .anyMatch(p -> p.getNombre().equalsIgnoreCase(nombre));
                        if (exists) {
                            continue;
                        }

                        Producto p = new Producto();
                        p.setNombre(nombre);
                        // categoria: puede venir anidada
                        JsonNode catNode = n.path("categoria");
                        String catNombre = null;
                        if (catNode.isObject()) {
                            catNombre = catNode.path("nombre").asText(null);
                        } else if (catNode.isTextual()) {
                            catNombre = catNode.asText(null);
                        }
                        Categoria cat = null;
                        if (catNombre != null) {
                            cat = categoriaRepository.findByNombre(catNombre);
                        }
                        if (cat == null) {
                            // si no existe, tomar la primera categoría (fallback)
                            cat = categoriaRepository.findByActiva(true).stream().findFirst().orElse(null);
                        }
                        if (cat == null) {
                            continue; // no hay dónde asociar
                        }
                        p.setCategoria(cat);
                        p.setPrecio(n.path("precio").asDouble(0.0));
                        p.setStock(n.path("stock").asInt(0));
                        p.setDisponible(n.path("disponible").asBoolean(p.getStock() > 0));
                        p.setImagen(n.path("imagen").asText(null));
                        p.setDescripcion(n.path("descripcion").asText(null));
                        productoRepository.save(p);
                    }
                }
            }

            System.out.println("\n✅ DataInitializer: carga inicial finalizada.");
            System.out.println("   📊 Categorías: " + categoriaRepository.count());
            System.out.println("   📦 Productos: " + productoRepository.count());
            System.out.println("   👥 Usuarios: " + usuarioRepository.count());

            // Mostrar resumen de usuarios creados
            System.out.println("\n🎉 USUARIOS DE PRUEBA CREADOS:");
            System.out.println("┌─────────────────────────────────────────────┬──────────────┐");
            System.out.println("│ Correo                                      │ Contraseña   │");
            System.out.println("├─────────────────────────────────────────────┼──────────────┤");
            System.out.println("│ superadmin@licoreria.com                    │ Admin123!    │");
            System.out.println("│ admin@licoreria.com                         │ password123  │");
            System.out.println("│ productos@licoreria.com                     │ password123  │");
            System.out.println("│ ventas@licoreria.com                        │ password123  │");
            System.out.println("│ cliente@licoreria.com                       │ password123  │");
            System.out.println("│ cliente2@licoreria.com                      │ password123  │");
            System.out.println("│ multiroles@licoreria.com                    │ password123  │");
            System.out.println("└─────────────────────────────────────────────┴──────────────┘");

        } catch (Exception e) {
            System.err.println("❌ Error en DataInitializer: " + e.getMessage());
            e.printStackTrace();
        }
    }
}