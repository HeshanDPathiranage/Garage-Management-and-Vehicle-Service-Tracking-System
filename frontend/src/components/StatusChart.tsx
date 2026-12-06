import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'

const colors = ['#d4af37', '#60a5fa', '#34d399', '#fb923c', '#c084fc', '#10b981', '#9ca3af']

export default function StatusChart({ data }: { data: { name: string; total: number }[] }) {
  return (
    <ResponsiveContainer width="100%" height="100%">
      <BarChart data={data} margin={{ top: 16, right: 12, left: -22, bottom: 0 }}>
        <CartesianGrid vertical={false} stroke="#2a2a2a" strokeDasharray="3 5" />
        <XAxis dataKey="name" axisLine={false} tickLine={false} tick={{ fill: '#9ca3af', fontSize: 11, fontFamily: 'var(--font-body)' }} dy={10} />
        <YAxis allowDecimals={false} axisLine={false} tickLine={false} tick={{ fill: '#9ca3af', fontSize: 11, fontFamily: 'var(--font-body)' }} />
        <Tooltip
          cursor={{ fill: 'rgba(255, 255, 255, 0.04)' }}
          contentStyle={{
            backgroundColor: '#1a1a1a',
            border: '1px solid #2a2a2a',
            borderRadius: 9,
            boxShadow: '0 12px 32px rgba(0, 0, 0, 0.65)',
            color: '#f3f4f6',
            fontSize: 12,
            fontFamily: 'var(--font-body)',
          }}
          labelStyle={{ color: '#d4af37', fontWeight: 600 }}
          itemStyle={{ color: '#f3f4f6' }}
        />
        <Bar dataKey="total" name="Job cards" radius={[5, 5, 0, 0]} maxBarSize={38}>
          {data.map((entry, index) => <Cell key={entry.name} fill={colors[index % colors.length]} />)}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}
