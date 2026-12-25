//! What Azzroid itself says to the person using it, in the languages of SigerOS. The words inside an app are the app's own.

/// Indonesian, English, Malay, Spanish, French, German.
const CODES: [&str; 6] = ["id", "en", "ms", "es", "fr", "de"];
const WORDS: &[[&str; 6]] = &[
    ["Aplikasi Android", "Android apps", "Apl Android", "Aplicaciones de Android", "Applications Android", "Android-Apps"],
    ["Belum ada aplikasi Android", "No Android apps yet", "Belum ada apl Android", "Aún no hay aplicaciones de Android", "Pas encore d’application Android", "Noch keine Android-Apps"],
    ["Simpan file .apk di folder Unduhan atau Dokumen.", "Put an .apk file in your Downloads or Documents folder.", "Simpan fail .apk dalam folder Muat Turun atau Dokumen.", "Guarda un archivo .apk en la carpeta Descargas o Documentos.", "Placez un fichier .apk dans le dossier Téléchargements ou Documents.", "Lege eine .apk-Datei in den Ordner Downloads oder Dokumente."],
    ["Klik untuk mencari lagi", "Click to look again", "Klik untuk mencari lagi", "Haz clic para buscar de nuevo", "Cliquez pour chercher à nouveau", "Zum erneuten Suchen klicken"],
    ["Belum bisa dijalankan", "Cannot run yet", "Belum boleh dijalankan", "Aún no se puede ejecutar", "Pas encore pris en charge", "Läuft noch nicht"],
    ["File rusak", "Damaged file", "Fail rosak", "Archivo dañado", "Fichier endommagé", "Datei beschädigt"],
    ["Aplikasi tidak bisa dibuka", "This app cannot be opened", "Apl ini tidak dapat dibuka", "No se puede abrir esta aplicación", "Impossible d’ouvrir cette application", "Diese App kann nicht geöffnet werden"],
    ["Klik untuk menutup", "Click to close", "Klik untuk menutup", "Haz clic para cerrar", "Cliquez pour fermer", "Zum Schließen klicken"],
    ["{} berhenti", "{} has stopped", "{} telah berhenti", "{} se ha detenido", "{} s’est arrêté", "{} wurde beendet"],
    ["File ini rusak atau belum selesai diunduh.", super::zip::BROKEN, "Fail ini rosak atau belum selesai dimuat turun.", "Este archivo está dañado o no se ha descargado por completo.", "Ce fichier est endommagé ou n’a pas été entièrement téléchargé.", "Diese Datei ist beschädigt oder nicht vollständig heruntergeladen."],
    ["Ini kumpulan beberapa APK. Azzroid butuh satu file .apk yang utuh.", "This is a bundle of several APKs. Azzroid needs a single, complete .apk file.", "Ini ialah gabungan beberapa APK. Azzroid memerlukan satu fail .apk yang lengkap.", "Es un paquete con varios APK. Azzroid necesita un único archivo .apk completo.", "C’est un lot de plusieurs APK. Azzroid a besoin d’un seul fichier .apk complet.", "Das ist ein Paket aus mehreren APKs. Azzroid braucht eine einzelne, vollständige .apk-Datei."],
    ["File ini bukan aplikasi Android.", "This file is not an Android app.", "Fail ini bukan apl Android.", "Este archivo no es una aplicación de Android.", "Ce fichier n’est pas une application Android.", "Diese Datei ist keine Android-App."],
    ["Aplikasi ini dibuat dengan {}, yang berupa kode mesin Android. Azzroid belum bisa menjalankannya.", "This app was made with {}, which is machine code for Android. Azzroid cannot run it yet.", "Apl ini dibuat dengan {}, iaitu kod mesin Android. Azzroid belum boleh menjalankannya.", "Esta aplicación está hecha con {}, que es código máquina de Android. Azzroid aún no puede ejecutarla.", "Cette application est faite avec {}, c’est-à-dire du code machine pour Android. Azzroid ne sait pas encore l’exécuter.", "Diese App wurde mit {} erstellt, also als Maschinencode für Android. Azzroid kann sie noch nicht ausführen."],
    ["Aplikasi ini tidak berisi kode yang bisa dijalankan.", "This app contains no code that can be run.", "Apl ini tidak mengandungi kod yang boleh dijalankan.", "Esta aplicación no contiene código que se pueda ejecutar.", "Cette application ne contient aucun code exécutable.", "Diese App enthält keinen ausführbaren Code."],
    ["Aplikasi ini tidak punya layar yang bisa dibuka.", "This app has no screen to open.", "Apl ini tiada skrin untuk dibuka.", "Esta aplicación no tiene ninguna pantalla que abrir.", "Cette application n’a aucun écran à ouvrir.", "Diese App hat keinen Bildschirm zum Öffnen."],
    ["Halaman web ini tidak bisa dibuka.", "This web page cannot be opened.", "Halaman web ini tidak dapat dibuka.", "No se puede abrir esta página web.", "Impossible d’ouvrir cette page web.", "Diese Webseite kann nicht geöffnet werden."],
    ["Oke", "OK", "OK", "Aceptar", "OK", "OK"],
    ["Batal", "Cancel", "Batal", "Cancelar", "Annuler", "Abbrechen"],
    ["Ya", "Yes", "Ya", "Sí", "Oui", "Ja"],
    ["Tidak", "No", "Tidak", "No", "Non", "Nein"],
    ["Salin", "Copy", "Salin", "Copiar", "Copier", "Kopieren"],
    ["Tempel", "Paste", "Tampal", "Pegar", "Coller", "Einfügen"],
    ["Potong", "Cut", "Potong", "Cortar", "Couper", "Ausschneiden"],
    ["Pilih semua", "Select all", "Pilih semua", "Seleccionar todo", "Tout sélectionner", "Alles auswählen"],
    ["Tidak diketahui", "Unknown", "Tidak diketahui", "Desconocido", "Inconnu", "Unbekannt"],
    ["Cari", "Search", "Cari", "Buscar", "Rechercher", "Suchen"],
    ["Disalin: tempel di tempat yang Anda mau", "Copied: paste it where you want to share it", "Disalin: tampal di tempat yang anda mahu", "Copiado: pégalo donde quieras compartirlo", "Copié : collez-le là où vous voulez le partager", "Kopiert: dort einfügen, wo es geteilt werden soll"],
    ["Tidak ada aplikasi untuk ini", "No app here can do this", "Tiada apl untuk ini", "Ninguna aplicación puede hacer esto", "Aucune application ne peut faire cela", "Dafür gibt es hier keine App"],
    ["Azzroid belum bisa memutar video", "Azzroid cannot play videos yet", "Azzroid belum boleh memainkan video", "Azzroid aún no puede reproducir vídeos", "Azzroid ne sait pas encore lire les vidéos", "Azzroid kann noch keine Videos abspielen"],
];

/// The words for the English text `s`; the text itself if there are none. Other languages get English.
pub fn tr<'a>(lang: &str, s: &'a str) -> &'a str {
    let at = CODES.iter().position(|c| *c == lang).unwrap_or(1);
    WORDS.iter().find(|w| w[1] == s).map_or(s, |w| w[at])
}
/// The same with `x` in the place of `{}`.
pub fn tr_with(lang: &str, s: &str, x: &str) -> String { tr(lang, s).replacen("{}", x, 1) }

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn every_text_is_in_every_language() {
        for w in WORDS { for s in w { assert!(!s.is_empty() && s.matches("{}").count() == w[0].matches("{}").count(), "{s}") } }
        assert_eq!(tr("de", "Android apps"), "Android-Apps");
        assert_eq!(tr("ja", "Click to close"), "Click to close");
        assert_eq!(tr("fr", "something else"), "something else");
        assert_eq!(tr_with("id", "{} has stopped", "Snake"), "Snake berhenti");
    }
}
