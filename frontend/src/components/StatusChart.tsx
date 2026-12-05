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

const colors = ['#d7a24a', '#5c80a8', '#658e72', '#bc8250', '#7d75ae', '#4b8c76', '#7f8a91']

export default function StatusChart({ data }: { data: { name: string; total: number }[] }) {
  return (
    <ResponsiveContainer width="100%" height="100%">
      <BarChart data={data} margin={{ top: 16, right: 12, left: -22, bottom: 0 }}>
        <CartesianGrid vertical={false} stroke="#ecebe7" strokeDasharray="3 5" />
        <XAxis dataKey="name" axisLine={false} tickLine={false} tick={{ fill: '#858981', fontSize: 11, fontFamily: 'var(--font-body)' }} dy={10} />
        <YAxis allowDecimals={false} axisLine={false} tickLine={false} tick={{ fill: '#a0a19a', fontSize: 11, fontFamily: 'var(--font-body)' }} />
        <Tooltip cursor={{ fill: '#f5f3ee' }} contentStyle={{ border: '1px solid #e8e5de', borderRadius: 9, boxShadow: '0 7px 20px #0000000c', fontSize: 12, fontFamily: 'var(--font-body)' }} />
        <Bar dataKey="total" name="Job cards" radius={[5, 5, 0, 0]} maxBarSize={38}>
          {data.map((entry, index) => <Cell key={entry.name} fill={colors[index % colors.length]} />)}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}
