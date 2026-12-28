using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Linq;
using System.Net.Http;
using System.Text;
using System.Threading;
using System.Threading.Tasks;

public static class OrderStressRunner {
  public static string Run(string url, string token, string productId, int total, int concurrency) {
    var client = new HttpClient();
    client.DefaultRequestHeaders.Add("X-Access-Token", token);
    var lat = new ConcurrentBag<long>();
    const char Q = (char)34;
    int ok = 0, fail = 0;
    Parallel.For(0, total, new ParallelOptions { MaxDegreeOfParallelism = concurrency }, i => {
      var sw = System.Diagnostics.Stopwatch.StartNew();
      try {
        var body = "{" + Q + "productId" + Q + ":" + Q + productId + Q + "," + Q + "quantity" + Q + ":1," + Q + "requestId" + Q + ":" + Q + "stress-" + Guid.NewGuid().ToString("N") + Q + "}";
        var r = client.PostAsync(url, new StringContent(body, Encoding.UTF8, "application/json")).GetAwaiter().GetResult();
        sw.Stop(); lat.Add(sw.ElapsedMilliseconds);
        if (r.IsSuccessStatusCode) Interlocked.Increment(ref ok); else Interlocked.Increment(ref fail);
      } catch { sw.Stop(); Interlocked.Increment(ref fail); }
    });
    var arr = new List<long>(lat); arr.Sort();
    long p95 = arr.Count == 0 ? 0 : arr[(int)Math.Min(arr.Count - 1, Math.Floor(arr.Count * 0.95))];
    double avg = arr.Count == 0 ? 0 : arr.ToArray().Average();
    double wall = Math.Max(0.001, (avg * arr.Count) / 1000.0 / Math.Max(1, concurrency));
    return string.Format("{0},{1},{2:F1},{3},{4:F1}", ok, fail, avg, p95, arr.Count / wall);
  }
}