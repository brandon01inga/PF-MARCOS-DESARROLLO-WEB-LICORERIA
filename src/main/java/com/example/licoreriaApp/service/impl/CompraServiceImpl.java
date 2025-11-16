// src/main/java/com/example/licoreriaApp/service/impl/CompraServiceImpl.java
package com.example.licoreriaApp.service.impl;

import com.example.licoreriaApp.model.*;
import com.example.licoreriaApp.repository.*;
import com.example.licoreriaApp.service.CompraService;
import com.example.licoreriaApp.service.CarritoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class CompraServiceImpl implements CompraService {

    private static final double TASA_IGV = 0.18;
    private static final double COSTO_ENVIO = 15.00;

    @Autowired
    private CompraRepository compraRepository;

    @Autowired
    private DetalleCompraRepository detalleCompraRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CarritoService carritoService;

    @Autowired
    private ProductoRepository productoRepository;

    @Override
    public Compra realizarCompra(Long usuarioId, String metodoPago, String direccionEntrega) {
        // Obtener usuario
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        // Obtener items del carrito
        List<ItemCarrito> itemsCarrito = carritoService.obtenerItems(usuarioId);
        if (itemsCarrito.isEmpty()) {
            throw new RuntimeException("El carrito está vacío");
        }

        // Crear la compra
        Compra compra = new Compra();
        compra.setUsuario(usuario);
        compra.setMetodoPago(metodoPago);
        compra.setDireccionEntrega(direccionEntrega);
        compra.setCostoEnvio(COSTO_ENVIO);

        // Calcular totales
        double subtotal = carritoService.calcularSubtotal(usuarioId);
        double igv = subtotal * TASA_IGV;
        double total = subtotal + igv + COSTO_ENVIO;

        compra.setSubtotal(subtotal);
        compra.setIgv(igv);
        compra.setTotal(total);

        // Guardar compra primero
        compra = compraRepository.save(compra);

        // Crear detalles de compra desde items del carrito
        for (ItemCarrito item : itemsCarrito) {
            DetalleCompra detalle = new DetalleCompra(
                    compra,
                    item.getProducto(),
                    item.getCantidad()
            );
            detalleCompraRepository.save(detalle);
            compra.getDetalles().add(detalle);
        }

        // Limpiar el carrito
        carritoService.limpiarCarrito(usuarioId);

        return compra;
    }

    @Override
    public Compra realizarCompraDirecta(
            String nombres, 
            String apellido, 
            String correo, 
            String telefono, 
            String direccion, 
            String metodoPago,
            List<Map<String, Object>> items) {
        
        // Validar que hay items
        if (items == null || items.isEmpty()) {
            throw new RuntimeException("El carrito está vacío");
        }

        // Buscar o crear usuario temporal con el correo
        Usuario usuario = usuarioRepository.findByCorreo(correo).orElse(null);
        if (usuario == null) {
            // Crear usuario temporal/invitado
            usuario = new Usuario();
            usuario.setUser("guest_" + System.currentTimeMillis()); // Username temporal único
            usuario.setNombres(nombres);
            usuario.setApellidoPaterno(apellido);
            usuario.setCorreo(correo);
            usuario.setNumero(telefono);
            usuario.setDireccion1(direccion);
            usuario.setPassword("GUEST_" + System.currentTimeMillis()); // Password temporal
            usuario = usuarioRepository.save(usuario);
        }

        // Crear la compra
        Compra compra = new Compra();
        compra.setUsuario(usuario);
        compra.setMetodoPago(metodoPago);
        compra.setDireccionEntrega(direccion);
        compra.setCostoEnvio(COSTO_ENVIO);

        // Calcular totales desde los items recibidos
        double subtotal = 0.0;
        for (Map<String, Object> item : items) {
            Integer productoId = (Integer) item.get("id");
            Integer cantidad = (Integer) item.get("cantidad");
            
            if (productoId != null && cantidad != null && cantidad > 0) {
                Producto producto = productoRepository.findById(productoId)
                    .orElseThrow(() -> new RuntimeException("Producto no encontrado: " + productoId));
                subtotal += producto.getPrecio() * cantidad;
            }
        }

        double igv = subtotal * TASA_IGV;
        double total = subtotal + igv + COSTO_ENVIO;

        compra.setSubtotal(subtotal);
        compra.setIgv(igv);
        compra.setTotal(total);

        // Guardar compra primero
        compra = compraRepository.save(compra);

        // Crear detalles de compra desde items recibidos
        for (Map<String, Object> item : items) {
            Integer productoId = (Integer) item.get("id");
            Integer cantidad = (Integer) item.get("cantidad");
            
            if (productoId != null && cantidad != null && cantidad > 0) {
                Producto producto = productoRepository.findById(productoId)
                    .orElseThrow(() -> new RuntimeException("Producto no encontrado: " + productoId));
                
                DetalleCompra detalle = new DetalleCompra(
                    compra,
                    producto,
                    cantidad
                );
                detalleCompraRepository.save(detalle);
                compra.getDetalles().add(detalle);
            }
        }

        return compra;
    }

    @Override
    public Compra obtenerCompraPorId(Long compraId) {
        Compra compra = compraRepository.findById(compraId)
                .orElseThrow(() -> new RuntimeException("Compra no encontrada"));

        // Inicializar detalles y productos para evitar LazyInitializationException
        if (compra.getDetalles() != null) {
            compra.getDetalles().forEach(d -> {
                if (d.getProducto() != null) {
                    // Acceso a propiedades para forzar la carga
                    d.getProducto().getId();
                    d.getProducto().getNombre();
                }
            });
        }

        return compra;
    }

    @Override
    public List<Compra> obtenerComprasPorUsuario(Long usuarioId) {
        List<Compra> compras = compraRepository.findByUsuarioIdOrderByFechaCompraDesc(usuarioId);

        // Inicializar detalles y productos para cada compra (evita problemas al renderizar en la vista)
        if (compras != null) {
            compras.forEach(c -> {
                if (c.getDetalles() != null) {
                    c.getDetalles().forEach(d -> {
                        if (d.getProducto() != null) {
                            d.getProducto().getId();
                            d.getProducto().getNombre();
                        }
                    });
                }
            });
        }

        return compras;
    }

    @Override
    public Compra actualizarEstado(Long compraId, EstadoCompra nuevoEstado) {
        Compra compra = obtenerCompraPorId(compraId);
        EstadoCompra estadoAnterior = compra.getEstado();
        
        // Si el estado cambia a CONFIRMADA, descontar el stock
        if (nuevoEstado == EstadoCompra.CONFIRMADA && estadoAnterior != EstadoCompra.CONFIRMADA) {
            descontarStockDeCompra(compra);
        }
        
        // Si el estado cambia de CONFIRMADA a otro (ej: cancelación), restaurar el stock
        if (estadoAnterior == EstadoCompra.CONFIRMADA && nuevoEstado != EstadoCompra.CONFIRMADA) {
            restaurarStockDeCompra(compra);
        }
        
        compra.setEstado(nuevoEstado);
        return compraRepository.save(compra);
    }
    
    /**
     * Descuenta el stock de los productos de una compra
     */
    private void descontarStockDeCompra(Compra compra) {
        if (compra.getDetalles() == null || compra.getDetalles().isEmpty()) {
            return;
        }
        
        for (DetalleCompra detalle : compra.getDetalles()) {
            Producto producto = detalle.getProducto();
            int cantidadComprada = detalle.getCantidad();
            int stockActual = producto.getStock();
            
            // Validar que hay suficiente stock
            if (stockActual < cantidadComprada) {
                throw new RuntimeException(
                    "Stock insuficiente para el producto: " + producto.getNombre() + 
                    ". Stock disponible: " + stockActual + ", requerido: " + cantidadComprada
                );
            }
            
            // Descontar stock
            int nuevoStock = stockActual - cantidadComprada;
            producto.setStock(nuevoStock);
            
            // Actualizar disponibilidad si el stock llega a 0
            if (nuevoStock == 0) {
                producto.setDisponible(false);
            }
            
            productoRepository.save(producto);
            
            System.out.println("✅ Stock actualizado - Producto: " + producto.getNombre() + 
                             " | Stock anterior: " + stockActual + 
                             " | Cantidad vendida: " + cantidadComprada + 
                             " | Stock nuevo: " + nuevoStock);
        }
    }
    
    /**
     * Restaura el stock de los productos cuando se cancela una compra confirmada
     */
    private void restaurarStockDeCompra(Compra compra) {
        if (compra.getDetalles() == null || compra.getDetalles().isEmpty()) {
            return;
        }
        
        for (DetalleCompra detalle : compra.getDetalles()) {
            Producto producto = detalle.getProducto();
            int cantidadComprada = detalle.getCantidad();
            int stockActual = producto.getStock();
            
            // Restaurar stock
            int nuevoStock = stockActual + cantidadComprada;
            producto.setStock(nuevoStock);
            
            // Marcar como disponible si tiene stock
            if (nuevoStock > 0) {
                producto.setDisponible(true);
            }
            
            productoRepository.save(producto);
            
            System.out.println("♻️ Stock restaurado - Producto: " + producto.getNombre() + 
                             " | Stock anterior: " + stockActual + 
                             " | Cantidad restaurada: " + cantidadComprada + 
                             " | Stock nuevo: " + nuevoStock);
        }
    }

    @Override
    public Compra asignarNumeroSeguimiento(Long compraId, String numeroSeguimiento) {
        Compra compra = obtenerCompraPorId(compraId);
        compra.setNumeroSeguimiento(numeroSeguimiento);
        return compraRepository.save(compra);
    }

    @Override
    public List<Compra> obtenerComprasPorEstado(EstadoCompra estado) {
        return compraRepository.findByEstado(estado);
    }

    @Override
    public List<Compra> obtenerTodasLasCompras() {
        return compraRepository.findAll();
    }

}
