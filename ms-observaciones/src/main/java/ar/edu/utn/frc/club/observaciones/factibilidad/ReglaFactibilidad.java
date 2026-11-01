package ar.edu.utn.frc.club.observaciones.factibilidad;

import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;

/** Contrato común de las reglas R8–R11 (Strategy). */
public interface ReglaFactibilidad {
    TipoRegla tipo();
    DatoRegla requiere();
    boolean aplicaA(CategoriaObservacion categoria);
    EvaluacionRegla evaluar(ContextoRegla contexto);
}