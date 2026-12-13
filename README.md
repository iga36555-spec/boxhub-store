# BoxHub – Twój sklep z aplikacjami na Android TV

## Gdzie jest plik APK sklepu
Zakładka **Releases** w tym repozytorium. Najnowszy plik zawsze jest tutaj:
`https://github.com/iga36555-spec/boxhub-store/releases/latest/download/BoxHub.apk`

Każda zmiana w kodzie (folder `app/`) sama buduje nową wersję i wpisuje ją do katalogu.
Dekodery z zainstalowanym sklepem dostaną okienko „Nowa wersja sklepu”.

## Jak dodać aplikację do sklepu
1. Wejdź w **Releases → Draft a new release**, tag np. `aplikacje`, przeciągnij pliki APK i opublikuj.
   Prawym przyciskiem na pliku → „Kopiuj adres linku”.
2. Otwórz plik `catalog/catalog.json` → ikona ołówka → dopisz aplikację w `"apps"`:

```json
{
  "name": "Nazwa w sklepie",
  "package": "nazwa.pakietu.aplikacji",
  "category": "Telewizja",
  "order": 1,
  "versionCode": 123,
  "versionName": "1.2.3",
  "desc": "Krótki opis widoczny w sklepie.",
  "url": "https://github.com/iga36555-spec/boxhub-store/releases/download/aplikacje/plik.apk",
  "icon": "icons/nazwa.png",
  "featured": false
}
```
3. **Commit changes**. Sklep pokaże zmianę po odświeżeniu (najpóźniej po minucie).

| Pole | Co znaczy |
|---|---|
| `category` | Kategoria (rząd w sklepie). Kolejność rzędów ustala lista `categories` na górze pliku. |
| `order` | Kolejność w rzędzie (1 = pierwsza). |
| `versionCode` | Numer wersji z APK. Gdy go podniesiesz, dekodery pokażą „Nowa wersja” i „Aktualizuj”. |
| `featured` | `true` = duży baner na górze sklepu. |
| `icon` | Plik PNG w `catalog/icons/` albo pełny link. Bez ikony sklep pokaże pierwszą literę. |
| `sha256` | (opcjonalnie) suma kontrolna APK – sklep odrzuci uszkodzony plik. |
| `hidden` | `true` = ukryj, bez usuwania z pliku. |

Kolor i nazwa sklepu: sekcja `"brand"` (`accent` to kolor przycisków).

Wrzucaj tylko aplikacje, które masz prawo rozpowszechniać.
