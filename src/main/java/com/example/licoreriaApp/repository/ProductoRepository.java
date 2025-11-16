// src/main/java/com/example/licoreriaApp/repository/ProductoRepository.java
package com.example.licoreriaApp.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.licoreriaApp.model.Producto;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Integer> {

    /**
     * Busca productos por ID de categoría
     */
    List<Producto> findByCategoria_Id(int categoriaId);

    /**
     * Busca productos por estado de disponibilidad
     */
    List<Producto> findByDisponible(boolean disponible);

    /**
     * Busca productos cuyo nombre contenga el texto (ignorando
     * mayúsculas/minúsculas)
     */
    List<Producto> findByNombreContainingIgnoreCase(String nombre);
}
