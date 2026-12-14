if (nexacro.Environment)
{
    var env = nexacro._environment = new nexacro.Environment();
    env.on_init = function ()
    {
        this.set_themeid("theme::appTeal");
        this.set_filesecurelevel("all");
        this.set_networksecurelevel("all");
        this.set_loadingimage("Img::waitimage.gif");
    };
    env.on_initEvent = function ()
    {
        // add event handler

    };
    env.loadTypeDefinition = function ()
    {
        nexacro._setTypeDefinitionURL("typedefintion.xml");
        nexacro._addService("xcssrc", "file", "./_resource_/_xcss_/", "none", null, "", "0", "0");
        nexacro._addService("theme", "file", "./_resource_/_theme_/", "none", null, "", "0", "0");
        nexacro._addService("initvalue", "file", "./_resource_/_initvalue_/", "none", null, "", "0", "0");
        nexacro._addService("imagerc", "file", "./_resource_/_images_/", "none", null, "", "0", "0");
        nexacro._addService("font", "file", "./_resource_/_font_/", "none", null, "", "0", "0");
        nexacro._addService("svcurl", "JSP", "/", "none", null, "", "0", "0");
        nexacro._addService("reporturl", "JSP", "http://localhost:8080", "none", null, "", "0", "0");
        nexacro._addService("IjectJS", "file", "./nexacrolib/component/IjectJS/", "none", null, "", "0", "0");
        nexacro._addService("ComService", "file", "./nexacrolib/component/ComService/", "none", null, "", "0", "0");
        nexacro._addService("EcoLibrary", "file", "./nexacrolib/component/EcoLibrary/", "none", null, "", "0", "0");
        nexacro._addService("Lib", "js", "./Lib/", "session", null, "", "0", "0");
        nexacro._addService("Img", "file", "./Img/", "session", null, "", "0", "0");
        nexacro._addService("chart", "file", "./NexaChart/", "session", null, "", "0", "0");
        nexacro._addService("_____FRAME_____", "bs", "./_____FRAME_____/", "none", null, "", "0", "0");
        nexacro._addService("Frame", "form", "./Frame/", "dynamic", null, "", "0", "0");
        nexacro._addService("MobileFrame", "form", "./MobileFrame/", "dynamic", null, "", "0", "0");
        nexacro._addService("ModuleFrame", "form", "./ModuleFrame/", "dynamic", null, "", "0", "0");
        nexacro._addService("SugangFrame", "form", "./SugangFrame/", "dynamic", null, "", "0", "0");
        nexacro._addService("Portlet", "form", "./Portlet/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____CMM_____", "bs", "./_____CMM_____/", "none", null, "", "0", "0");
        nexacro._addService("CMM/CODE", "form", "./CMM/CODE/", "dynamic", null, "", "0", "0");
        nexacro._addService("CMM/SYST", "form", "./CMM/SYST/", "dynamic", null, "", "0", "0");
        nexacro._addService("CMM/DEVL", "form", "./CMM/DEVL/", "dynamic", null, "", "0", "0");
        nexacro._addService("CMM/PPUP", "form", "./CMM/PPUP/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____HAK_____", "bs", "./_____HAK_____/", "none", null, "", "0", "0");
        nexacro._addService("hak/cgt", "form", "./hak/cgt/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/ccs", "form", "./hak/ccs/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/ccr", "form", "./hak/ccr/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/cgd", "form", "./hak/cgd/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/css", "form", "./hak/css/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/crs", "form", "./hak/crs/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/csr", "form", "./hak/csr/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/suo", "form", "./hak/suo/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/cuj", "form", "./hak/cuj/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/cte", "form", "./hak/cte/", "dynamic", null, "", "0", "0");
        nexacro._addService("hak/cms", "form", "./hak/cms/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____GRD_____", "bs", "./_____GRD_____/", "none", null, "", "0", "0");
        nexacro._addService("grd/gcs", "form", "./grd/gcs/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/gcr", "form", "./grd/gcr/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/get", "form", "./grd/get/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/ggd", "form", "./grd/ggd/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/gss", "form", "./grd/gss/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/grs", "form", "./grd/grs/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/gsr", "form", "./grd/gsr/", "dynamic", null, "", "0", "0");
        nexacro._addService("grd/ggt", "form", "./grd/ggt/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____ENT_____", "bs", "./_____ENT_____/", "none", null, "", "0", "0");
        nexacro._addService("ent/cet", "form", "./ent/cet/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____ADM_____", "bs", "./_____ADM_____/", "none", null, "", "0", "0");
        nexacro._addService("adm/aps", "form", "./adm/aps/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/apr", "form", "./adm/apr/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/abg", "form", "./adm/abg/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/apc", "form", "./adm/apc/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/aas", "form", "./adm/aas/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/aeq", "form", "./adm/aeq/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/aac", "form", "./adm/aac/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/afd", "form", "./adm/afd/", "dynamic", null, "", "0", "0");
        nexacro._addService("adm/apl", "form", "./adm/apl/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____PPE_____", "bs", "./_____PPE_____/", "none", null, "", "0", "0");
        nexacro._addService("ppe/adr", "form", "./ppe/adr/", "dynamic", null, "", "0", "0");
        nexacro._addService("ppe/aem", "form", "./ppe/aem/", "dynamic", null, "", "0", "0");
        nexacro._addService("ppe/akc", "form", "./ppe/akc/", "dynamic", null, "", "0", "0");
        nexacro._addService("ppe/lec", "form", "./ppe/lec/", "dynamic", null, "", "0", "0");
        nexacro._addService("ppe/phy", "form", "./ppe/phy/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____SRV_____", "bs", "./_____SRV_____/", "none", null, "", "0", "0");
        nexacro._addService("srv/ssp", "form", "./srv/ssp/", "dynamic", null, "", "0", "0");
        nexacro._addService("srv/prf", "form", "./srv/prf/", "dynamic", null, "", "0", "0");
        nexacro._addService("srv/vot", "form", "./srv/vot/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____DEVELOPER_____", "bs", "./_____DEVELOPER_____/", "none", null, "", "0", "0");
        nexacro._addService("Template", "form", "./Template/", "none", null, "", "0", "0");
        nexacro._addService("Sample", "form", "./Sample/", "none", null, "", "0", "0");
        nexacro._addService("Pattern", "form", "./Pattern/", "none", null, "", "0", "0");
        nexacro._addService("_____NEXA_CHART_____", "bs", "./_____NEXA_CHART_____/", "none", null, "", "0", "0");
        nexacro._addService("BasicChart", "form", "./NexaChart/basicChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("BubbleChart", "form", "./NexaChart/bubbleChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("GaugeChart", "form", "./NexaChart/gaugeChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("PieChart", "form", "./NexaChart/pieChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("RadarChart", "form", "./NexaChart/radarChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("RoseChart", "form", "./NexaChart/roseChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("FloatChart", "form", "./NexaChart/floatChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("PyramidChart", "form", "./NexaChart/pyramidChart/", "dynamic", null, "", "0", "0");
        nexacro._addService("_____STUDY_____", "bs", "./_____STUDY_____/", "none", null, "", "0", "0");
        nexacro._addService("STUDY", "form", "./STUDY/", "dynamic", null, "", "0", "0");
    	nexacro._component_uri = (nexacro._arg_compurl ? nexacro._arg_compurl : "./nexacrolib/component/");
    	nexacro._theme_uri = "./_resource_/_theme_/";
    	// load components
        var registerclass = [
        		{"id":"Div", "classname":"nexacro.Div", "type":"JavaScript"},
        		{"id":"Button", "classname":"nexacro.Button", "type":"JavaScript"},
        		{"id":"PopupDiv", "classname":"nexacro.PopupDiv", "type":"JavaScript"},
        		{"id":"Combo", "classname":"nexacro.Combo", "type":"JavaScript"},
        		{"id":"CheckBox", "classname":"nexacro.CheckBox", "type":"JavaScript"},
        		{"id":"ListBox", "classname":"nexacro.ListBox", "type":"JavaScript"},
        		{"id":"Edit", "classname":"nexacro.Edit", "type":"JavaScript"},
        		{"id":"MaskEdit", "classname":"nexacro.MaskEdit", "type":"JavaScript"},
        		{"id":"TextArea", "classname":"nexacro.TextArea", "type":"JavaScript"},
        		{"id":"Menu", "classname":"nexacro.Menu", "type":"JavaScript"},
        		{"id":"Tab", "classname":"nexacro.Tab", "type":"JavaScript"},
        		{"id":"ImageViewer", "classname":"nexacro.ImageViewer", "type":"JavaScript"},
        		{"id":"Radio", "classname":"nexacro.Radio", "type":"JavaScript"},
        		{"id":"Calendar", "classname":"nexacro.Calendar", "type":"JavaScript"},
        		{"id":"Static", "classname":"nexacro.Static", "type":"JavaScript"},
        		{"id":"Grid", "classname":"nexacro.Grid", "type":"JavaScript"},
        		{"id":"Spin", "classname":"nexacro.Spin", "type":"JavaScript"},
        		{"id":"PopupMenu", "classname":"nexacro.PopupMenu", "type":"JavaScript"},
        		{"id":"GroupBox", "classname":"nexacro.GroupBox", "type":"JavaScript"},
        		{"id":"ProgressBar", "classname":"nexacro.ProgressBar", "type":"JavaScript"},
        		{"id":"Plugin", "classname":"nexacro.Plugin", "type":"JavaScript"},
        		{"id":"Dataset", "classname":"nexacro.NormalDataset", "type":"JavaScript"},
        		{"id":"ListView", "classname":"nexacro.ListView", "type":"JavaScript"},
        		{"id":"WebBrowser", "classname":"nexacro.WebBrowser", "type":"JavaScript"},
        		{"id":"FileUpload", "classname":"nexacro.FileUpload", "type":"JavaScript"},
        		{"id":"FileDownload", "classname":"nexacro.FileDownload", "type":"JavaScript"},
        		{"id":"ExtFileUpload", "classname":"nexacro.ExtFileUpload", "type":"JavaScript"},
        		{"id":"ExtFileDownload", "classname":"nexacro.ExtFileDownload", "type":"JavaScript"},
        		{"id":"RdReport", "classname":"nexacro.RdReport", "type":"JavaScript"},
        		{"id":"Wysiwyg", "classname":"nexacro.Wysiwyg", "type":"JavaScript"},
        		{"id":"Previewer", "classname":"nexacro.Previewer", "type":"JavaScript"},
        		{"id":"NxPivot", "classname":"nexacro.NxPivot", "type":"JavaScript"},
        		{"id":"BasicChart", "classname":"nexacro.BasicChart", "type":"JavaScript"},
        		{"id":"BubbleChart", "classname":"nexacro.BubbleChart", "type":"JavaScript"},
        		{"id":"GaugeChart", "classname":"nexacro.GaugeChart", "type":"JavaScript"},
        		{"id":"PieChart", "classname":"nexacro.PieChart", "type":"JavaScript"},
        		{"id":"RadarChart", "classname":"nexacro.RadarChart", "type":"JavaScript"},
        		{"id":"RoseChart", "classname":"nexacro.RoseChart", "type":"JavaScript"},
        		{"id":"FloatChart", "classname":"nexacro.FloatChart", "type":"JavaScript"},
        		{"id":"PyramidChart", "classname":"nexacro.PyramidChart", "type":"JavaScript"}
        ];
    	nexacro._addClasses(registerclass);
    };
    env.on_loadVariables = function ()
    {
        // Variables

        // Cookies

        // HTTP Header

    };
	env.on_loadDeviceAdaptors = function ()
	{
        // load device adatpor

	};
    // User Script
    env.registerScript("environment.xml", function() {
    if(nexacro.Wysiwyg){
        nexacro.Wysiwyg.prototype._setWaitCursor = nexacro._emptyFn;
    }

    if(nexacro.WebCommander){
        nexacro.WebCommander.prototype.setWaitCursor = nexacro._emptyFn;
    }
    });
					
    env = null;
}
