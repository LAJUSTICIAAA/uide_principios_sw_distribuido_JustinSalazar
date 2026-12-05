package tcp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public final class CharacterCatalog {

    public static final String WIN_IMAGE = "imagencuandoganas.jpg";
    public static final String LOSE_IMAGE = "imagencuandopierdes.jpg";

    public static final String WIN_AUDIO = "ganadorsonido.mp3";
    public static final String LOSE_AUDIO = "sonidoderrota.mp3";
    public static final String CORRECT_AUDIO = "sonidoacierto.mp3";
    public static final String WRONG_AUDIO = "sonidoerror.mp3";
    public static final String TIMER_AUDIO = "contador.mp3";

    private static final List<CharacterEntry> CHARACTERS = List.of(
            new CharacterEntry(
                    "alex",
                    "Alex de Madagascar",
                    "El león famoso del zoológico de Nueva York en Madagascar.",
                    List.of("alex", "alex de madagascar", "alex el leon", "alex madagascar", "madagascar"),
                    List.of("alexmagadascar.jpg", "alexmagadascar2.jpg"),
                    List.of("alexmagadascaraudio-8sgs.mp3", "alexmagadascaraudio2-9sgs.mp3"),
                    List.of(
                            "\"¡Los pingüinos son psicóticos!\"",
                            "\"Tú eres un soñador, Martín, siempre lo has sido.\"",
                            "\"¡Viva la locura!\"",
                            "\"¡Soy un rey! Y tú… tú no lo eres.\""
                    )
            ),
            new CharacterEntry(
                    "capitan_america",
                    "Capitán América",
                    "Steve Rogers, el primer Vengador y su escudo de vibranio.",
                    List.of("capitan america", "steve rogers", "el capitan america", "cap"),
                    List.of("capitanamerica.jpg", "capitanamerica2.jpg"),
                    List.of("capitanamerica.mp3"),
                    List.of(
                            "\"Vengadores, unidos.\"",
                            "\"Seguiría todo el día.\"",
                            "\"El precio de la libertad es alto.\"",
                            "\"Lenguaje.\""
                    )
            ),
            new CharacterEntry(
                    "coco",
                    "Miguel Rivera (Coco)",
                    "El niño de Coco que sueña con ser músico y viaja a la Tierra de los Muertos.",
                    List.of("coco", "miguel", "miguel rivera", "miguel coco"),
                    List.of("coco.jpg", "coco2.jpg"),
                    List.of("coco.mp3"),
                    List.of(
                            "\"Toda mi vida siempre hubo algo dentro de mí. Algo que me hacía diferente.\"",
                            "\"El resto del mundo obedece reglas, pero yo obedezco a mi corazón.\"",
                            "\"Tengo que aprovechar mi oportunidad. Tocaré en la plaza de los mariachis aunque me cueste la vida.\"",
                            "\"No tienes que perdonarlo, pero no debemos olvidarlo.\""
                    )
            ),
            new CharacterEntry(
                    "kung_fu_panda",
                    "Po (Kung Fu Panda)",
                    "El panda fan de los fideos que termina siendo el Guerrero Dragón.",
                    List.of("po", "kung fu panda", "guerrero dragon", "el guerrero dragon", "po kung fu panda"),
                    List.of("kungfupanda.jpg", "kungfupanda2.jpg"),
                    List.of("kungfupanda.mp3"),
                    List.of(
                            "\"No hay ningún ingrediente secreto... Sólo eres tú.\"",
                            "\"Ya sé quién soy.\"",
                            "\"Amigo, yo... ¡soy el Guerrero Dragón!\"",
                            "\"Lo único que importa es en lo que tú decides convertirte.\""
                    )
            ),
            new CharacterEntry(
                    "patricio",
                    "Patricio Estrella",
                    "La estrella de mar rosada, mejor amigo de Bob Esponja.",
                    List.of("patricio", "patricio estrella", "patrick", "patrick star"),
                    List.of("patricioestrella.jpg", "patricioestrella2.png"),
                    List.of("patricioestrellaaudio-8sgs.mp3", "patricioestrellaaudio2-8sgs.mp3"),
                    List.of(
                            "\"No somos cavernícolas.\"",
                            "\"Tal vez sea estúpido, pero también es tonto.\"",
                            "\"Las maquinaciones internas de mi mente son un enigma.\"",
                            "\"¿La mayonesa es un instrumento?\""
                    )
            ),
            new CharacterEntry(
                    "shrek",
                    "Shrek",
                    "El ogro verde que solo quería paz en su pantano.",
                    List.of("shrek", "el ogro shrek"),
                    List.of("shrek.jpg", "shrek2.jpg"),
                    List.of("shrek.mp3"),
                    List.of(
                            "\"Los ogros son como cebollas.\"",
                            "\"Mejor afuera que adentro, siempre lo he dicho.\"",
                            "\"A la vieja muerta me la bajan de la mesa.\"",
                            "\"Doy clases los jueves, no cobro mucho.\""
                    )
            )
    );

    private CharacterCatalog() {
    }

    public static List<CharacterEntry> getAll() {
        return CHARACTERS;
    }

    public static Path resolveAssetDir(String folderName) {
        Path[] candidates = new Path[]{
                Paths.get("..", folderName),
                Paths.get(folderName),
                Paths.get("Autonomo2", folderName),
                Paths.get("..", "..", folderName)
        };
        for (Path candidate : candidates) {
            Path normalized = candidate.toAbsolutePath().normalize();
            if (Files.isDirectory(normalized)) {
                return normalized;
            }
        }
        return Paths.get("..", folderName).toAbsolutePath().normalize();
    }
}
