# ADR 004 · Reports, locations and photos

Accepted for Phase 3. LOST and FOUND share fields, filters, authorization and a lifecycle. A constrained discriminator preserves their distinction. A new report starts ACTIVE. Only its owner can edit while active or move it once to CLOSED or WITHDRAWN. There is no recovery or ownership decision at this stage.

## Submission and media

```mermaid
sequenceDiagram
  actor Member
  participant J as ReportService
  participant I as ImageCodec
  participant P as PostgreSQL
  participant M as MinIO
  Member->>J: Bearer, JSON part and up to five files
  J->>P: Check category, revision, owner and retained IDs
  loop Each new image
    J->>I: Validate format and dimensions, redraw JPEG
    J->>P: Commit staging UUID
    J->>M: Write sanitized bytes
  end
  J->>P: In one transaction write report, note and ordered links
  alt Current revision
    P-->>J: Commit
    J-->>Member: Item and private note
  else Stale edit
    P-->>J: Roll back
    J-->>Member: 412
  end
```

PostgreSQL owns visibility. The browser requests /media/{id} with a bearer token and receives bytes only after a current permission check. This avoids outstanding signed URLs remaining usable after withdrawal. It costs backend bandwidth. Keep object credentials off the client. Use a dedicated least-privilege storage identity and review the storage distribution before production. Local setup uses the isolated MinIO root credentials.

SQL cannot roll back an S3 write. PhotoStore commits an object reservation before storage I/O, then ReportService uses TransactionTemplate to attach the ordered set atomically with the report and owner-only note. A scheduled sweep every 30 minutes handles up to 100 unattached reservations older than an hour. Deletion removes bytes before the reservation, allowing retries. File dimensions are checked before full decoding. The synchronized decoder limits transient heap use. This can queue uploads under load. Re-encoding drops embedded metadata and may alter image orientation or transparency. Visible details in a photograph remain visible.

## Location and filtering

Round latitude and longitude to two decimals on the client and again on the server for writes. This is a grid, not a guaranteed privacy radius. Do not enter home addresses. Longitude is the first coordinate passed to ST_MakePoint. Geography uses metre-based distances. ST_DWithin filters and ST_Distance ranks eligible rows. Displayed distance is to a rounded report point. Points can fall on opposite sides of a search boundary after rounding.

JdbcClient binds values, and sort expressions come from an enum. An indexed subquery returns at most five photo IDs per row without one application round trip per item. Search reads 13 rows to display 12 and detect another page. Offset pagination has a stable UUID tie break but pages may shift when data changes. Literal substring search and deep offsets need measurement before adding indexes or cursor pagination.

Leaflet shows the current result page. Coincident locations share one marker, whose popup links to every item there. Text nodes keep titles out of raw HTML. The browser contacts OpenStreetMap for visible tiles and shares viewport and network information. Keep attribution visible and review the [tile usage policy](https://operations.osmfoundation.org/policies/tiles/) before scaling. Manual coordinate entry and list results remain usable without tiles.
