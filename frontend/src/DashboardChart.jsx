import React from 'react';
import {AreaChart,Area,XAxis,YAxis,Tooltip,ResponsiveContainer,CartesianGrid} from 'recharts';
export default function DashboardChart({data}){
  return <div className="chart"><ResponsiveContainer width="100%" height="100%"><AreaChart data={data}>
    <defs><linearGradient id="lat" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#a98bff" stopOpacity=".24"/><stop offset="100%" stopColor="#a98bff" stopOpacity="0"/></linearGradient></defs>
    <CartesianGrid stroke="#252c37" vertical={false}/><XAxis dataKey="time" stroke="#657083" tickLine={false} axisLine={false}/><YAxis stroke="#657083" tickLine={false} axisLine={false}/><Tooltip contentStyle={{background:'#171e28',border:'1px solid #303948',borderRadius:8}}/><Area type="monotone" dataKey="latency" name="Latency (ms)" stroke="#a98bff" fill="url(#lat)" strokeWidth={2}/>
  </AreaChart></ResponsiveContainer></div>
}
