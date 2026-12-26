import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

def client = vars.getObject('http')
if (!client) {
    client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    vars.putObject('http', client)
}
def call = { path, body = null, contentType = 'application/json', expected = 200 ->
    def uri = URI.create('http://127.0.0.1:' + props.get('webPort') + '/api/v1' + path)
    def req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
        .header('Authorization', 'Bearer ' + System.getenv('LL_BENCH_ACCESS'))
    if (body != null) req.header('Content-Type', contentType).POST(HttpRequest.BodyPublishers.ofString(body))
    def result = client.send(req.build(), HttpResponse.BodyHandlers.ofString())
    SampleResult.setResponseCode(result.statusCode().toString())
    if (result.statusCode() != expected) throw new IllegalStateException('Unexpected HTTP status ' + result.statusCode())
    return new JsonSlurper().parseText(result.body())
}

def id = vars.get('reportId')
def path = '/items/' + id
switch (SampleResult.getSampleLabel()) {
    case 'Warmup':
    case 'Catalog':
        assert call('/categories').contains('Bags')
        break
    case 'Create':
        vars.remove('reportId')
        def title = 'Bench-' + UUID.randomUUID().toString()
        vars.put('title', title)
        def data = [kind:'FOUND', title:title, category:'Bags', description:'Fictional canvas bag', area:'Library',
                    lat:12.97, lng:77.59, occurredAt:Instant.now().minusSeconds(60).toString(), retain:[], version:0]
        def boundary = UUID.randomUUID().toString()
        def multipart = '--' + boundary + '\r\nContent-Disposition: form-data; name="report"; filename="report.json"\r\n' +
            'Content-Type: application/json\r\n\r\n' + JsonOutput.toJson(data) + '\r\n--' + boundary + '--\r\n'
        def item = call('/items', multipart, 'multipart/form-data; boundary=' + boundary, 201).item
        vars.put('reportId', item.id)
        break
    case 'Keyword':
        assert call('/search?q=' + vars.get('title')).items.any { it.id == id }
        break
    case 'Radius':
        assert call('/search?lat=12.97&lng=77.59&radiusKm=1&sort=NEAREST&kind=FOUND&mine=true').items.any { it.id == id }
        break
    case 'Async ready':
        def deadline = System.nanoTime() + 60000000000L
        while (true) {
            def state = call(path+'/matches').job.state
            if (state == 'DONE') break
            if (state == 'FAILED' || System.nanoTime() > deadline) throw new IllegalStateException('Processing unavailable')
            Thread.sleep(500)
        }
        break
    case 'Matches':
        assert call(path+'/matches').state == 'READY'
        break
    case 'Close':
        assert call(path+'/status','{"status":"CLOSED","version":0}').item.status == 'CLOSED'
        break
}
SampleResult.setSuccessful(true)
