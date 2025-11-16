// src/main/java/com/example/licoreriaApp/controller/ProductoController.java
package com.example.licoreriaApp.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.licoreriaApp.model.Producto;
import com.example.licoreriaApp.service.CategoriaService;
import com.example.licoreriaApp.service.ProductoService;

@Controller
public class ProductoController {

    @Autowired
    private ProductoService productoService;

    @Autowired
    private CategoriaService categoriaService;

    /**
     * Muestra la página con el listado completo de productos
     */
    @GetMapping("/productos")
    public String listarProductos(Model model) {
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("categorias", categoriaService.listarActivas());
        return "productos";
    }

    /**
     * Muestra los detalles de un producto específico y productos relacionados
     */
    @GetMapping("/producto/{id}")
    public String detalleProducto(@PathVariable int id, Model model) {
        Producto producto = productoService.obtenerPorId(id);

        if (producto == null) {
            model.addAttribute("producto", null);
            return "detalles-productos";
        }

        model.addAttribute("producto", producto);

        // Obtener productos relacionados de la misma categoría (máximo 4)
        if (producto.getCategoria() != null) {
            List<Producto> relacionados = productoService
                    .buscarPorCategoria(producto.getCategoria().getId())
                    .stream()
                    .filter(p -> p.getId() != id && p.isDisponible())
                    .limit(4)
                    .toList();

            model.addAttribute("productosRelacionados", relacionados);
        }

        return "detalles-productos";
    }

    /**
     * Busca productos por nombre según el término de búsqueda
     */
    @GetMapping("/productos/buscar")
    public String buscarProductos(@RequestParam String query, Model model) {
        model.addAttribute("productos", productoService.buscarPorNombre(query));
        model.addAttribute("categorias", categoriaService.listarActivas());
        model.addAttribute("query", query);
        return "productos";
    }
}
