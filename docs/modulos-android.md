# Módulos locales para Android

En Estudio → Biblioteca personal, importa un archivo JSON UTF-8 de hasta 20 MB. Solo usa material con licencia o permiso verificable. El importador no obtiene recursos de Internet y la declaración de licencia no equivale a una verificación legal.

Formato 1:

```json
{
  "format": 1,
  "id": "mi-recurso",
  "title": "Mis notas originales",
  "source": "Autor del recurso",
  "license": "Contenido propio, uso personal",
  "entries": [
    {
      "title": "Entrada de ejemplo",
      "text": "Escribe aquí tu explicación original.",
      "strong": "",
      "original": "",
      "transliteration": "",
      "morphology": "",
      "reference": "Juan 3:16",
      "literal": ""
    }
  ]
}
```

Los campos de idiomas originales son opcionales. El visor muestra datos importados; no inventa equivalencias Strong, traducciones ni alineaciones. Para crear un corpus interlineal, cada entrada puede representar una palabra o unidad textual y declarar la referencia. Conserva el archivo fuente para volver a importarlo. Los módulos son independientes del respaldo JSON personal.
