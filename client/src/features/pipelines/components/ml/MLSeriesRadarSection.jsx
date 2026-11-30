import { Bar, BarChart, CartesianGrid, Cell, LabelList, Legend, PolarAngleAxis, PolarGrid, PolarRadiusAxis, Radar, RadarChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { CHART_COLORS, COLORS } from "@/constants/colors";
import { CustomTip } from "@/shared/ui/CustomTip";
import { formatCompactEuro } from "@/utils/formatters";
import styles from "./MLContent.module.css";

export function MLSeriesRadarSection({ model }) {
  return (
    <div className={styles.seriesSection}>
      {model.wsTop5.length > 0 ? (
        <>
          <div className={styles.gridTwoMb14}>
            <div className={`glass-card-sm ${styles.card20}`}>
              <div className={styles.cardTitleMb12}>Radar top {model.wsTop5.length} groupes (séries)</div>
              <ResponsiveContainer width="100%" height={280}>
                <RadarChart cx="50%" cy="50%" outerRadius={100} data={model.wsRadarData}>
                  <PolarGrid stroke={COLORS.grey100} />
                  <PolarAngleAxis dataKey="metric" tick={{ fill: COLORS.grey700, fontSize: 10 }} />
                  <PolarRadiusAxis angle={90} domain={[0, 100]} tick={{ fill: COLORS.grey500, fontSize: 8 }} />
                  {model.wsTop5.map((id, idx) => (
                    <Radar
                      key={id}
                      name={id}
                      dataKey={id}
                      stroke={CHART_COLORS[idx % CHART_COLORS.length]}
                      fill={CHART_COLORS[idx % CHART_COLORS.length]}
                      fillOpacity={0.12}
                      strokeWidth={2}
                    />
                  ))}
                  <Legend />
                  <Tooltip wrapperClassName={styles.radarTooltip} formatter={(v) => [`${v.toFixed(0)}/100`]} />
                </RadarChart>
              </ResponsiveContainer>
            </div>
            <div className={`glass-card-sm ${styles.card20}`}>
              <div className={styles.cardTitleMb12}>Stabilité CV par série</div>
              <ResponsiveContainer width="100%" height={280}>
                <BarChart data={model.cvData} layout="vertical" margin={{ top: 4, right: 40, bottom: 4, left: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} horizontal={false} />
                  <XAxis type="number" unit="%" tick={{ fontSize: 9, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
                  <YAxis type="category" dataKey="name" tick={{ fontSize: 9, fill: COLORS.grey700 }} tickLine={false} axisLine={false} width={100} />
                  <Tooltip formatter={(v) => [`${v}%`, "CV"]} />
                  <Bar dataKey="cv" name="CV %" radius={[0, 6, 6, 0]}>
                    {model.cvData.map((row) => {
                      let fill = COLORS.success;
                      if (row.cv > 25) fill = COLORS.warning;
                      else if (row.cv > 15) fill = COLORS.info;
                      return <Cell key={row.name} fill={fill} />;
                    })}
                    <LabelList dataKey="cv" position="right" formatter={(v) => `${v}%`} className={styles.chartLabel9} />
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
          {model.muData.length > 0 && (
            <div className={`glass-card-sm ${styles.card20} ${styles.legend10}`}>
              <div className={styles.cardTitleMb12}>Fourchettes de montants prévus</div>
              <ResponsiveContainer width="100%" height={180}>
                <BarChart data={model.muData} margin={{ top: 4, right: 12, bottom: 4, left: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={COLORS.grey100} vertical={false} />
                  <XAxis dataKey="name" tick={{ fontSize: 9, fill: COLORS.grey700 }} tickLine={false} />
                  <YAxis tickFormatter={formatCompactEuro} tick={{ fontSize: 9, fill: COLORS.grey500 }} tickLine={false} axisLine={false} />
                  <Tooltip content={<CustomTip />} />
                  <Bar dataKey="low" name="Seuil min" fill={COLORS.success} fillOpacity={0.4} radius={[4, 4, 0, 0]} />
                  <Bar dataKey="mu" name="Référence moyenne" fill={COLORS.info} fillOpacity={0.8} radius={[4, 4, 0, 0]} />
                  <Bar dataKey="high" name="Seuil max" fill={COLORS.warning} fillOpacity={0.4} radius={[4, 4, 0, 0]} />
                  <Legend />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </>
      ) : (
        <div className={`glass-card-sm ${styles.emptySeries}`}>Lancez le pipeline workspace pour générer les données de séries.</div>
      )}
    </div>
  );
}
