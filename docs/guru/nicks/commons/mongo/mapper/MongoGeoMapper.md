# MongoGeoMapper

`guru.nicks.commons.mongo.mapper.MongoGeoMapper` — module `commons-mongo-starter`.

MapStruct mapper between Spring Data Geo types and `GeoPointDto` (a `lat`/`lon` record from the `rest-dto` module): `org.springframework.data.geo.Point` / `GeoJsonPoint` to DTO and back. Use it in your app's own mappers via `uses = MongoGeoMapper.class` when documents carry geo fields.

## Overview

- `@Mapper(config = DefaultMapStructConfig.class)` — follows the commons' default MapStruct configuration (declared as a class, not an interface).
- `GeoPointDto toDto(Point source)` — `lat = source.getY()`, `lon = source.getX()`; `null` → `null`.
- `GeoJsonPoint toPoint(GeoPointDto dto)` — `new GeoJsonPoint(dto.lon(), dto.lat())`; `null` → `null`.
- The DTO axis convention: latitude is the Y coordinate, longitude is X.

## Quick Start

```java
import guru.nicks.commons.mongo.mapper.MongoGeoMapper;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

MongoGeoMapper mapper = new MongoGeoMapper();

GeoPointDto dto = mapper.toDto(new Point(-122.4194, 37.7749)); // lon, lat
// -> GeoPointDto[lat=37.7749, lon=-122.4194]

GeoJsonPoint stored = mapper.toPoint(dto); // Mongo geo field representation
```

## Examples

### Using from another mapper

MapStruct picks the conversion methods up automatically when your mapper references this one:

```java
import guru.nicks.commons.mongo.mapper.MongoGeoMapper;
import org.mapstruct.Mapper;

@Mapper(config = DefaultMapStructConfig.class, uses = MongoGeoMapper.class)
public interface PlaceDtoMapper {

    PlaceDto toDto(PlaceDocument document); // its 'GeoJsonPoint location' field becomes 'GeoPointDto'

}
```

### Storing coordinates from a client DTO

```java
PlaceDocument place = PlaceDocument.builder()
        .location(mongoGeoMapper.toPoint(request.getLocation())) // GeoPointDto -> GeoJsonPoint
        .build();
placeRepository.save(place);
```

## Notes

- **Order of coordinates differs by type:** Spring's `Point` constructor takes `(x, y)` = `(lon, lat)`, while `GeoJsonPoint` stores longitude first too (`(lon, lat)`) — the mapper hides this detail, never pass raw DTO values into constructors yourself.
- **Null-safe both ways:** each method returns `null` for a `null` argument, so optional geo fields map cleanly.
- **Geo queries are out of scope:** the mapper only converts representations; near/within queries are built with Mongo's own criteria on the stored `GeoJsonPoint` field.

## See Also

- [Module README](../../../../../../README.md)
