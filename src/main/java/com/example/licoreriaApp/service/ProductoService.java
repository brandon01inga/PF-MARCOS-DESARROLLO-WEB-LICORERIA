// src/main/java/com/example/licoreriaApp/service/ProductoService.java
package com.example.licoreriaApp.service;

import java.util.List;

import com.example.licoreriaApp.model.Producto;

public interface ProductoService {

    List<Producto> listarTodos();

    Producto obtenerPorId(int id);

    Producto guardar(Producto producto);

    void eliminar(int id);

    List<Producto> buscarPorCategoria(int categoriaId);

    List<Producto> buscarPorNombre(String nombre);

    // Métodos adicionales para el dashboard
    long contarTotal();

    long contarDisponibles();

    double calcularValorStockTotal();
}