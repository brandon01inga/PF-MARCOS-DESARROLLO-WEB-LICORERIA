// src/main/java/com/example/licoreriaApp/service/impl/ProductoServiceImpl.java
package com.example.licoreriaApp.service.impl;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.example.licoreriaApp.model.Producto;
import com.example.licoreriaApp.repository.ProductoRepository;
import com.example.licoreriaApp.service.ProductoService;

@Service
public class ProductoServiceImpl implements ProductoService {

    @Autowired
    private ProductoRepository productoRepository;

    @Override
    public List<Producto> listarTodos() {
        return productoRepository.findAll();
    }

    @Override
    public Producto obtenerPorId(int id) {
        return productoRepository.findById(id).orElse(null);
    }

    @Override
    public Producto guardar(Producto producto) {
        return productoRepository.save(producto);
    }

    @Override
    public void eliminar(int id) {
        productoRepository.deleteById(id);
    }

    @Override
    public List<Producto> buscarPorCategoria(int categoriaId) {
        return productoRepository.findByCategoria_Id(categoriaId);
    }

    @Override
    public List<Producto> buscarPorNombre(String nombre) {
        return productoRepository.findByNombreContainingIgnoreCase(nombre);
    }

    @Override
    public long contarTotal() {
        return productoRepository.count();
    }

    @Override
    public long contarDisponibles() {
        return productoRepository.findByDisponible(true).size();
    }

    @Override
    public double calcularValorStockTotal() {
        List<Producto> productos = productoRepository.findAll();
        return productos.stream()
                .mapToDouble(p -> p.getPrecio() * p.getStock())
                .sum();
    }
}