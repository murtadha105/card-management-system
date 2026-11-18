(function () {
  var table = document.getElementById('rt-feedback');
  if (!table) { return; }
  var body = table.tBodies[0];
  var search = document.getElementById('rt-search');
  var count = document.getElementById('rt-count');
  var total = body.rows.length;

  function cellValue(row, i) {
    var cell = row.cells[i];
    return (cell.getAttribute('data-v') || cell.textContent).trim().toLowerCase();
  }

  table.tHead.querySelectorAll('th[data-sort]').forEach(function (th, index) {
    th.querySelector('button').addEventListener('click', function () {
      var asc = th.getAttribute('aria-sort') !== 'ascending';
      table.tHead.querySelectorAll('th').forEach(function (other) { other.removeAttribute('aria-sort'); });
      th.setAttribute('aria-sort', asc ? 'ascending' : 'descending');
      var rows = Array.prototype.slice.call(body.rows);
      rows.sort(function (a, b) {
        var x = cellValue(a, index), y = cellValue(b, index);
        var dash = (x === '\u2014') - (y === '\u2014');
        if (dash !== 0) { return dash; }
        return (x < y ? -1 : x > y ? 1 : 0) * (asc ? 1 : -1);
      });
      rows.forEach(function (row) { body.appendChild(row); });
    });
  });

  var topic = document.getElementById('rt-topic');
  var agent = document.getElementById('rt-agent');

  function fill(select, column) {
    var seen = {};
    Array.prototype.forEach.call(body.rows, function (row) {
      var v = row.cells[column].textContent.trim();
      if (v && v !== '—') { seen[v] = true; }
    });
    Object.keys(seen).sort().forEach(function (v) {
      var o = document.createElement('option');
      o.value = v; o.textContent = v;
      select.appendChild(o);
    });
  }
  if (topic) { fill(topic, 2); }
  if (agent) { fill(agent, 5); }

  function apply() {
    var q = search ? search.value.trim().toLowerCase() : '';
    var shown = 0;
    Array.prototype.forEach.call(body.rows, function (row) {
      var match = (q === '' || row.textContent.toLowerCase().indexOf(q) !== -1)
        && (!topic || topic.value === '' || row.cells[2].textContent.trim() === topic.value)
        && (!agent || agent.value === '' || row.cells[5].textContent.trim() === agent.value);
      row.hidden = !match;
      if (match) { shown++; }
    });
    count.textContent = shown === total ? total + ' answers' : shown + ' of ' + total + ' answers';
  }
  [search, topic, agent].forEach(function (el) {
    if (el) { el.addEventListener(el === search ? 'input' : 'change', apply); }
  });
})();
